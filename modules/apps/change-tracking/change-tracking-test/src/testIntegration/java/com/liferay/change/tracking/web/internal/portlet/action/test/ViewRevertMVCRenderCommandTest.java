/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.change.tracking.web.internal.portlet.action.test;

import com.liferay.arquillian.extension.junit.bridge.junit.Arquillian;
import com.liferay.change.tracking.constants.CTConstants;
import com.liferay.change.tracking.model.CTCollection;
import com.liferay.change.tracking.service.CTCollectionLocalService;
import com.liferay.change.tracking.service.CTProcessLocalService;
import com.liferay.layout.test.util.LayoutTestUtil;
import com.liferay.petra.lang.SafeCloseable;
import com.liferay.petra.string.StringBundler;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.kernel.change.tracking.CTCollectionThreadLocal;
import com.liferay.portal.kernel.json.JSONArray;
import com.liferay.portal.kernel.json.JSONObject;
import com.liferay.portal.kernel.model.Group;
import com.liferay.portal.kernel.model.Layout;
import com.liferay.portal.kernel.portlet.bridges.mvc.MVCRenderCommand;
import com.liferay.portal.kernel.security.permission.PermissionCheckerFactoryUtil;
import com.liferay.portal.kernel.service.CompanyLocalService;
import com.liferay.portal.kernel.service.LayoutLocalService;
import com.liferay.portal.kernel.test.ReflectionTestUtil;
import com.liferay.portal.kernel.test.portlet.MockLiferayPortletRenderRequest;
import com.liferay.portal.kernel.test.portlet.MockLiferayPortletRenderResponse;
import com.liferay.portal.kernel.test.rule.AggregateTestRule;
import com.liferay.portal.kernel.test.rule.DeleteAfterTestRun;
import com.liferay.portal.kernel.test.util.GroupTestUtil;
import com.liferay.portal.kernel.test.util.RandomTestUtil;
import com.liferay.portal.kernel.test.util.TestPropsValues;
import com.liferay.portal.kernel.theme.ThemeDisplay;
import com.liferay.portal.kernel.util.LocaleUtil;
import com.liferay.portal.kernel.util.Portal;
import com.liferay.portal.kernel.util.WebKeys;
import com.liferay.portal.test.rule.Inject;
import com.liferay.portal.test.rule.LiferayIntegrationTestRule;
import com.liferay.portal.test.rule.PermissionCheckerMethodTestRule;

import java.util.ArrayList;
import java.util.List;

import org.junit.Assert;
import org.junit.Before;
import org.junit.ClassRule;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import org.springframework.mock.web.MockHttpServletRequest;

/**
 * @author David Truong
 */
@RunWith(Arquillian.class)
public class ViewRevertMVCRenderCommandTest {

	@ClassRule
	@Rule
	public static final AggregateTestRule aggregateTestRule =
		new AggregateTestRule(
			new LiferayIntegrationTestRule(),
			PermissionCheckerMethodTestRule.INSTANCE);

	@Before
	public void setUp() throws Exception {
		_group = GroupTestUtil.addGroup();
	}

	@Test
	public void testRender() throws Exception {
		Layout modifiedLayout = LayoutTestUtil.addTypePortletLayout(_group);

		CTCollection ctCollection = _addCTCollection();

		Layout addedLayout = null;

		try (SafeCloseable safeCloseable =
				CTCollectionThreadLocal.setCTCollectionIdWithSafeCloseable(
					ctCollection.getCtCollectionId())) {

			addedLayout = LayoutTestUtil.addTypePortletLayout(_group);

			_layoutLocalService.updateName(
				modifiedLayout.getPlid(), RandomTestUtil.randomString(),
				LocaleUtil.toLanguageId(LocaleUtil.getDefault()));
		}

		_ctProcessLocalService.addCTProcess(
			ctCollection.getUserId(), ctCollection.getCtCollectionId());

		Object viewRevertDisplayContext = _render(ctCollection);

		JSONObject addedLayoutJSONObject = _getChangeJSONObject(
			addedLayout, viewRevertDisplayContext);

		Assert.assertEquals(
			CTConstants.CT_CHANGE_TYPE_DELETION,
			addedLayoutJSONObject.getInt("changeType"));
		Assert.assertFalse(addedLayoutJSONObject.getBoolean("conflict"));
		Assert.assertEquals(
			_group.getName(LocaleUtil.getDefault()),
			addedLayoutJSONObject.getString("siteName"));

		JSONObject modifiedLayoutJSONObject = _getChangeJSONObject(
			modifiedLayout, viewRevertDisplayContext);

		Assert.assertEquals(
			CTConstants.CT_CHANGE_TYPE_MODIFICATION,
			modifiedLayoutJSONObject.getInt("changeType"));
		Assert.assertFalse(modifiedLayoutJSONObject.getBoolean("conflict"));
		Assert.assertEquals(
			_group.getName(LocaleUtil.getDefault()),
			modifiedLayoutJSONObject.getString("siteName"));

		Assert.assertNull(
			ReflectionTestUtil.invoke(
				viewRevertDisplayContext, "getErrorMessage", new Class<?>[0]));

		JSONArray conflictsJSONArray = ReflectionTestUtil.invoke(
			viewRevertDisplayContext, "getConflictsJSONArray",
			new Class<?>[0]);

		Assert.assertEquals(0, conflictsJSONArray.length());

		CTCollection laterCTCollection = _addCTCollection();

		try (SafeCloseable safeCloseable =
				CTCollectionThreadLocal.setCTCollectionIdWithSafeCloseable(
					laterCTCollection.getCtCollectionId())) {

			_layoutLocalService.updateName(
				modifiedLayout.getPlid(), RandomTestUtil.randomString(),
				LocaleUtil.toLanguageId(LocaleUtil.getDefault()));
		}

		_ctProcessLocalService.addCTProcess(
			laterCTCollection.getUserId(),
			laterCTCollection.getCtCollectionId());

		viewRevertDisplayContext = _render(ctCollection);

		Assert.assertFalse(
			_getChangeJSONObject(
				addedLayout, viewRevertDisplayContext
			).getBoolean(
				"conflict"
			));
		Assert.assertTrue(
			_getChangeJSONObject(
				modifiedLayout, viewRevertDisplayContext
			).getBoolean(
				"conflict"
			));

		conflictsJSONArray = ReflectionTestUtil.invoke(
			viewRevertDisplayContext, "getConflictsJSONArray",
			new Class<?>[0]);

		JSONObject conflictJSONObject = null;

		for (int i = 0; i < conflictsJSONArray.length(); i++) {
			JSONObject jsonObject = conflictsJSONArray.getJSONObject(i);

			if (_getModelKey(modifiedLayout).equals(
					jsonObject.getString("modelKey"))) {

				conflictJSONObject = jsonObject;
			}
		}

		Assert.assertNotNull(
			conflictsJSONArray.toString(), conflictJSONObject);
		Assert.assertEquals(
			laterCTCollection.getCtCollectionId(),
			conflictJSONObject.getLong("ctCollectionId"));
		Assert.assertEquals(
			laterCTCollection.getName(),
			conflictJSONObject.getString("ctCollectionName"));
	}

	@Test
	public void testRenderWithUnpublishedCTCollection() throws Exception {
		CTCollection ctCollection = _addCTCollection();

		Object viewRevertDisplayContext = _render(ctCollection);

		Assert.assertEquals(
			StringBundler.concat(
				"Unable to revert \"", ctCollection.getName(),
				"\" because it is not published."),
			ReflectionTestUtil.invoke(
				viewRevertDisplayContext, "getErrorMessage", new Class<?>[0]));
	}

	private CTCollection _addCTCollection() throws Exception {
		CTCollection ctCollection = _ctCollectionLocalService.addCTCollection(
			null, TestPropsValues.getCompanyId(), TestPropsValues.getUserId(),
			0, RandomTestUtil.randomString(), null);

		_ctCollections.add(ctCollection);

		return ctCollection;
	}

	private JSONObject _getChangeJSONObject(
		Layout layout, Object viewRevertDisplayContext) {

		JSONArray changesJSONArray = ReflectionTestUtil.invoke(
			viewRevertDisplayContext, "getChangesJSONArray", new Class<?>[0]);

		for (int i = 0; i < changesJSONArray.length(); i++) {
			JSONObject changeJSONObject = changesJSONArray.getJSONObject(i);

			if (_getModelKey(layout).equals(
					changeJSONObject.getString("modelKey"))) {

				return changeJSONObject;
			}
		}

		throw new AssertionError(changesJSONArray.toString());
	}

	private String _getModelKey(Layout layout) {
		return StringBundler.concat(
			_portal.getClassNameId(Layout.class), StringPool.DASH,
			layout.getPlid());
	}

	private Object _render(CTCollection ctCollection) throws Exception {
		MockHttpServletRequest mockHttpServletRequest =
			new MockHttpServletRequest();

		ThemeDisplay themeDisplay = new ThemeDisplay();

		themeDisplay.setCompany(
			_companyLocalService.getCompany(TestPropsValues.getCompanyId()));
		themeDisplay.setLocale(LocaleUtil.getDefault());
		themeDisplay.setPermissionChecker(
			PermissionCheckerFactoryUtil.create(TestPropsValues.getUser()));
		themeDisplay.setRequest(mockHttpServletRequest);
		themeDisplay.setUser(TestPropsValues.getUser());

		mockHttpServletRequest.setAttribute(
			WebKeys.THEME_DISPLAY, themeDisplay);

		MockLiferayPortletRenderRequest mockLiferayPortletRenderRequest =
			new MockLiferayPortletRenderRequest(mockHttpServletRequest);

		mockLiferayPortletRenderRequest.addParameter(
			"ctCollectionId",
			String.valueOf(ctCollection.getCtCollectionId()));

		Assert.assertEquals(
			"/publications/view_revert.jsp",
			_mvcRenderCommand.render(
				mockLiferayPortletRenderRequest,
				new MockLiferayPortletRenderResponse()));

		return mockLiferayPortletRenderRequest.getAttribute(
			"VIEW_REVERT_DISPLAY_CONTEXT");
	}

	@Inject
	private CompanyLocalService _companyLocalService;

	@Inject
	private CTCollectionLocalService _ctCollectionLocalService;

	@DeleteAfterTestRun
	private final List<CTCollection> _ctCollections = new ArrayList<>();

	@Inject
	private CTProcessLocalService _ctProcessLocalService;

	@DeleteAfterTestRun
	private Group _group;

	@Inject
	private LayoutLocalService _layoutLocalService;

	@Inject(
		filter = "mvc.command.name=/change_tracking/view_revert",
		type = MVCRenderCommand.class
	)
	private MVCRenderCommand _mvcRenderCommand;

	@Inject
	private Portal _portal;

}