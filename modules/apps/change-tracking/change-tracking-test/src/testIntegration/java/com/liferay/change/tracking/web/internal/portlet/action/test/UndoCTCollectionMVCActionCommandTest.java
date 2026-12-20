/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.change.tracking.web.internal.portlet.action.test;

import com.liferay.arquillian.extension.junit.bridge.junit.Arquillian;
import com.liferay.change.tracking.constants.CTConstants;
import com.liferay.change.tracking.constants.CTPortletKeys;
import com.liferay.change.tracking.model.CTCollection;
import com.liferay.change.tracking.model.CTEntry;
import com.liferay.change.tracking.service.CTCollectionLocalService;
import com.liferay.change.tracking.service.CTEntryLocalService;
import com.liferay.change.tracking.service.CTProcessLocalService;
import com.liferay.layout.test.util.LayoutTestUtil;
import com.liferay.petra.lang.SafeCloseable;
import com.liferay.portal.kernel.change.tracking.CTCollectionThreadLocal;
import com.liferay.portal.kernel.json.JSONFactory;
import com.liferay.portal.kernel.json.JSONObject;
import com.liferay.portal.kernel.model.Group;
import com.liferay.portal.kernel.model.Layout;
import com.liferay.portal.kernel.portlet.bridges.mvc.MVCActionCommand;
import com.liferay.portal.kernel.security.permission.PermissionCheckerFactoryUtil;
import com.liferay.portal.kernel.service.CompanyLocalService;
import com.liferay.portal.kernel.service.LayoutLocalService;
import com.liferay.portal.kernel.test.portlet.MockLiferayPortletActionRequest;
import com.liferay.portal.kernel.test.portlet.MockLiferayPortletActionResponse;
import com.liferay.portal.kernel.test.rule.AggregateTestRule;
import com.liferay.portal.kernel.test.rule.DeleteAfterTestRun;
import com.liferay.portal.kernel.test.util.GroupTestUtil;
import com.liferay.portal.kernel.test.util.RandomTestUtil;
import com.liferay.portal.kernel.test.util.TestPropsValues;
import com.liferay.portal.kernel.theme.ThemeDisplay;
import com.liferay.portal.kernel.util.HttpComponentsUtil;
import com.liferay.portal.kernel.util.LocaleUtil;
import com.liferay.portal.kernel.util.Portal;
import com.liferay.portal.kernel.util.URLCodec;
import com.liferay.portal.kernel.util.WebKeys;
import com.liferay.portal.kernel.workflow.WorkflowConstants;
import com.liferay.portal.test.rule.Inject;
import com.liferay.portal.test.rule.LiferayIntegrationTestRule;
import com.liferay.portal.test.rule.PermissionCheckerMethodTestRule;

import jakarta.portlet.ActionRequest;

import java.util.ArrayList;
import java.util.List;

import org.junit.Assert;
import org.junit.Before;
import org.junit.ClassRule;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * @author David Truong
 */
@RunWith(Arquillian.class)
public class UndoCTCollectionMVCActionCommandTest {

	@ClassRule
	@Rule
	public static final AggregateTestRule aggregateTestRule =
		new AggregateTestRule(
			new LiferayIntegrationTestRule(),
			PermissionCheckerMethodTestRule.INSTANCE);

	@Before
	public void setUp() throws Exception {
		_group = GroupTestUtil.addGroup();

		_layout = LayoutTestUtil.addTypePortletLayout(_group);

		_ctCollection = _addCTCollection();

		_name = _layout.getName(LocaleUtil.getDefault());

		try (SafeCloseable safeCloseable =
				CTCollectionThreadLocal.setCTCollectionIdWithSafeCloseable(
					_ctCollection.getCtCollectionId())) {

			_layoutLocalService.updateName(
				_layout.getPlid(), RandomTestUtil.randomString(),
				LocaleUtil.toLanguageId(LocaleUtil.getDefault()));
		}

		_ctProcessLocalService.addCTProcess(
			_ctCollection.getUserId(), _ctCollection.getCtCollectionId());
	}

	@Test
	public void testProcessAction() throws Exception {
		JSONObject jsonObject = _processAction(false, "now");

		CTCollection revertCTCollection = _getRevertCTCollection(jsonObject);

		Assert.assertEquals(
			WorkflowConstants.STATUS_APPROVED, revertCTCollection.getStatus());
		Assert.assertEquals(
			"/change_tracking/view_history",
			_getMVCRenderCommandName(jsonObject));

		Layout layout = _layoutLocalService.getLayout(_layout.getPlid());

		Assert.assertEquals(_name, layout.getName(LocaleUtil.getDefault()));
	}

	@Test
	public void testProcessActionWithLaterPublication() throws Exception {
		CTCollection laterCTCollection = _addCTCollection();

		try (SafeCloseable safeCloseable =
				CTCollectionThreadLocal.setCTCollectionIdWithSafeCloseable(
					laterCTCollection.getCtCollectionId())) {

			_layoutLocalService.updateName(
				_layout.getPlid(), RandomTestUtil.randomString(),
				LocaleUtil.toLanguageId(LocaleUtil.getDefault()));
		}

		_ctProcessLocalService.addCTProcess(
			laterCTCollection.getUserId(),
			laterCTCollection.getCtCollectionId());

		int ctCollectionsCount =
			_ctCollectionLocalService.getCTCollectionsCount();

		JSONObject jsonObject = _processAction(false, "now");

		Assert.assertEquals(
			"Confirm that reverting \"" + _ctCollection.getName() +
				"\" can overwrite changes from later publications.",
			jsonObject.getString("errorMessage"));
		Assert.assertEquals(
			ctCollectionsCount,
			_ctCollectionLocalService.getCTCollectionsCount());

		jsonObject = _processAction(true, "later");

		CTCollection revertCTCollection = _getRevertCTCollection(jsonObject);

		Assert.assertEquals(
			WorkflowConstants.STATUS_DRAFT, revertCTCollection.getStatus());
	}

	@Test
	public void testProcessActionWithPublishTimeLater() throws Exception {
		Layout layout = _layoutLocalService.getLayout(_layout.getPlid());

		String name = layout.getName(LocaleUtil.getDefault());

		JSONObject jsonObject = _processAction(false, "later");

		CTCollection revertCTCollection = _getRevertCTCollection(jsonObject);

		Assert.assertEquals(
			WorkflowConstants.STATUS_DRAFT, revertCTCollection.getStatus());
		Assert.assertEquals(
			"/change_tracking/view_changes",
			_getMVCRenderCommandName(jsonObject));

		CTEntry ctEntry = _ctEntryLocalService.fetchCTEntry(
			revertCTCollection.getCtCollectionId(),
			_portal.getClassNameId(Layout.class), _layout.getPlid());

		Assert.assertEquals(
			CTConstants.CT_CHANGE_TYPE_MODIFICATION, ctEntry.getChangeType());

		layout = _layoutLocalService.getLayout(_layout.getPlid());

		Assert.assertEquals(name, layout.getName(LocaleUtil.getDefault()));
	}

	private CTCollection _addCTCollection() throws Exception {
		CTCollection ctCollection = _ctCollectionLocalService.addCTCollection(
			null, TestPropsValues.getCompanyId(), TestPropsValues.getUserId(),
			0, RandomTestUtil.randomString(), null);

		_ctCollections.add(ctCollection);

		return ctCollection;
	}

	private String _getMVCRenderCommandName(JSONObject jsonObject) {
		return URLCodec.decodeURL(
			HttpComponentsUtil.getParameter(
				jsonObject.getString("revertedRedirectURL"),
				"_" + CTPortletKeys.PUBLICATIONS + "_mvcRenderCommandName",
				false));
	}

	private CTCollection _getRevertCTCollection(JSONObject jsonObject)
		throws Exception {

		CTCollection ctCollection = _ctCollectionLocalService.getCTCollection(
			jsonObject.getLong("ctCollectionId"));

		_ctCollections.add(ctCollection);

		return ctCollection;
	}

	private JSONObject _processAction(
			boolean confirmConflicts, String publishTime)
		throws Exception {

		MockHttpServletRequest mockHttpServletRequest =
			new MockHttpServletRequest();

		ThemeDisplay themeDisplay = new ThemeDisplay();

		themeDisplay.setCompany(
			_companyLocalService.getCompany(TestPropsValues.getCompanyId()));
		themeDisplay.setLayout(_layout);
		themeDisplay.setLocale(LocaleUtil.getDefault());
		themeDisplay.setPermissionChecker(
			PermissionCheckerFactoryUtil.create(TestPropsValues.getUser()));
		themeDisplay.setPlid(_layout.getPlid());
		themeDisplay.setRequest(mockHttpServletRequest);
		themeDisplay.setUser(TestPropsValues.getUser());

		mockHttpServletRequest.setAttribute(
			WebKeys.THEME_DISPLAY, themeDisplay);

		MockLiferayPortletActionRequest mockLiferayPortletActionRequest =
			new MockLiferayPortletActionRequest(mockHttpServletRequest);

		mockLiferayPortletActionRequest.setParameter(
			ActionRequest.ACTION_NAME, "/change_tracking/undo_ct_collection");
		mockLiferayPortletActionRequest.setParameter(
			"confirmConflicts", String.valueOf(confirmConflicts));
		mockLiferayPortletActionRequest.setParameter(
			"ctCollectionId",
			String.valueOf(_ctCollection.getCtCollectionId()));
		mockLiferayPortletActionRequest.setParameter(
			"publishTime", publishTime);

		MockLiferayPortletActionResponse mockLiferayPortletActionResponse =
			new MockLiferayPortletActionResponse();

		_mvcActionCommand.processAction(
			mockLiferayPortletActionRequest, mockLiferayPortletActionResponse);

		MockHttpServletResponse mockHttpServletResponse =
			(MockHttpServletResponse)
				mockLiferayPortletActionResponse.getHttpServletResponse();

		return _jsonFactory.createJSONObject(
			mockHttpServletResponse.getContentAsString());
	}

	@Inject
	private CompanyLocalService _companyLocalService;

	private CTCollection _ctCollection;

	@Inject
	private CTCollectionLocalService _ctCollectionLocalService;

	@DeleteAfterTestRun
	private final List<CTCollection> _ctCollections = new ArrayList<>();

	@Inject
	private CTEntryLocalService _ctEntryLocalService;

	@Inject
	private CTProcessLocalService _ctProcessLocalService;

	@DeleteAfterTestRun
	private Group _group;

	@Inject
	private JSONFactory _jsonFactory;

	private Layout _layout;

	@Inject
	private LayoutLocalService _layoutLocalService;

	@Inject(filter = "mvc.command.name=/change_tracking/undo_ct_collection")
	private MVCActionCommand _mvcActionCommand;

	private String _name;

	@Inject
	private Portal _portal;

}