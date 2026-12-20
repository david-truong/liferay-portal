/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.change.tracking.web.internal.portlet.action.test;

import com.liferay.arquillian.extension.junit.bridge.junit.Arquillian;
import com.liferay.change.tracking.exception.CTPublishBlockedException;
import com.liferay.change.tracking.model.CTCollection;
import com.liferay.change.tracking.publish.PublishBlocker;
import com.liferay.change.tracking.scheduler.PublishScheduler;
import com.liferay.change.tracking.scheduler.ScheduledPublishInfo;
import com.liferay.change.tracking.service.CTCollectionLocalService;
import com.liferay.journal.test.util.JournalTestUtil;
import com.liferay.petra.lang.SafeCloseable;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.kernel.change.tracking.CTCollectionThreadLocal;
import com.liferay.portal.kernel.json.JSONArray;
import com.liferay.portal.kernel.json.JSONFactory;
import com.liferay.portal.kernel.json.JSONObject;
import com.liferay.portal.kernel.portlet.bridges.mvc.MVCActionCommand;
import com.liferay.portal.kernel.test.portlet.MockLiferayPortletActionRequest;
import com.liferay.portal.kernel.test.portlet.MockLiferayPortletActionResponse;
import com.liferay.portal.kernel.test.rule.AggregateTestRule;
import com.liferay.portal.kernel.test.util.RandomTestUtil;
import com.liferay.portal.kernel.test.util.TestPropsValues;
import com.liferay.portal.kernel.theme.ThemeDisplay;
import com.liferay.portal.kernel.util.LocaleUtil;
import com.liferay.portal.kernel.util.Time;
import com.liferay.portal.kernel.util.WebKeys;
import com.liferay.portal.kernel.workflow.WorkflowConstants;
import com.liferay.portal.test.rule.Inject;
import com.liferay.portal.test.rule.LiferayIntegrationTestRule;
import com.liferay.portal.test.rule.PermissionCheckerMethodTestRule;

import jakarta.portlet.ActionRequest;
import jakarta.portlet.PortletException;

import java.util.Date;

import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.ClassRule;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import org.springframework.mock.web.MockHttpServletResponse;

/**
 * @author Shuyang Zhou
 */
@RunWith(Arquillian.class)
public class SchedulePublicationMVCActionCommandTest {

	@ClassRule
	@Rule
	public static final AggregateTestRule aggregateTestRule =
		new AggregateTestRule(
			new LiferayIntegrationTestRule(),
			PermissionCheckerMethodTestRule.INSTANCE);

	@Before
	public void setUp() throws Exception {
		_ctCollection = _ctCollectionLocalService.addCTCollection(
			null, TestPropsValues.getCompanyId(), TestPropsValues.getUserId(),
			0, RandomTestUtil.randomString(), null);
	}

	@After
	public void tearDown() throws Exception {
		_publishScheduler.unschedulePublish(_ctCollection.getCtCollectionId());

		_ctCollectionLocalService.deleteCTCollection(
			_ctCollectionLocalService.getCTCollection(
				_ctCollection.getCtCollectionId()));
	}

	@Test
	public void testProcessAction() throws Exception {
		try (SafeCloseable safeCloseable =
				CTCollectionThreadLocal.setCTCollectionIdWithSafeCloseable(
					_ctCollection.getCtCollectionId())) {

			JournalTestUtil.addArticle(
				TestPropsValues.getGroupId(), RandomTestUtil.randomString(),
				StringPool.BLANK);
		}

		long time = (System.currentTimeMillis() / Time.SECOND) * Time.SECOND;

		Date publishDate = new Date(time + Time.DAY);

		_processAction(publishDate, "/change_tracking/schedule_publication");

		Date reschedulePublishDate = new Date(time + (2 * Time.DAY));

		_processAction(
			reschedulePublishDate, "/change_tracking/reschedule_publication");
	}

	@Test
	public void testProcessActionWhenCTCollectionIsEmpty() throws Exception {
		MockLiferayPortletActionResponse mockLiferayPortletActionResponse =
			new MockLiferayPortletActionResponse();

		try {
			_mvcActionCommand.processAction(
				_createMockLiferayPortletActionRequest(
					new Date(System.currentTimeMillis() + Time.DAY),
					"/change_tracking/schedule_publication"),
				mockLiferayPortletActionResponse);

			Assert.fail();
		}
		catch (PortletException portletException) {
			Assert.assertTrue(
				portletException.getCause() instanceof
					CTPublishBlockedException);
		}

		JSONObject jsonObject = _getJSONObject(
			mockLiferayPortletActionResponse);

		JSONArray publishBlockersJSONArray = jsonObject.getJSONArray(
			"publishBlockers");

		Assert.assertEquals(
			publishBlockersJSONArray.toString(), 1,
			publishBlockersJSONArray.length());

		JSONObject publishBlockerJSONObject =
			publishBlockersJSONArray.getJSONObject(0);

		Assert.assertEquals(
			PublishBlocker.TYPE_EMPTY,
			publishBlockerJSONObject.getString("type"));

		CTCollection ctCollection = _ctCollectionLocalService.getCTCollection(
			_ctCollection.getCtCollectionId());

		Assert.assertNull(ctCollection.getScheduledDate());
		Assert.assertEquals(
			WorkflowConstants.STATUS_DRAFT, ctCollection.getStatus());
		Assert.assertNull(
			_publishScheduler.getScheduledPublishInfo(ctCollection));
	}

	private MockLiferayPortletActionRequest
			_createMockLiferayPortletActionRequest(
				Date publishDate, String actionName)
		throws Exception {

		MockLiferayPortletActionRequest mockLiferayPortletActionRequest =
			new MockLiferayPortletActionRequest();

		ThemeDisplay themeDisplay = new ThemeDisplay();

		themeDisplay.setLocale(LocaleUtil.getDefault());
		themeDisplay.setUser(TestPropsValues.getUser());

		mockLiferayPortletActionRequest.setAttribute(
			WebKeys.THEME_DISPLAY, themeDisplay);

		mockLiferayPortletActionRequest.setParameter(
			ActionRequest.ACTION_NAME, actionName);
		mockLiferayPortletActionRequest.setParameter(
			"ctCollectionId",
			String.valueOf(_ctCollection.getCtCollectionId()));
		mockLiferayPortletActionRequest.setParameter(
			"publishTime", String.valueOf(publishDate.getTime()));

		return mockLiferayPortletActionRequest;
	}

	private JSONObject _getJSONObject(
			MockLiferayPortletActionResponse mockLiferayPortletActionResponse)
		throws Exception {

		MockHttpServletResponse mockHttpServletResponse =
			(MockHttpServletResponse)
				mockLiferayPortletActionResponse.getHttpServletResponse();

		return _jsonFactory.createJSONObject(
			mockHttpServletResponse.getContentAsString());
	}

	private void _processAction(Date publishDate, String actionName)
		throws Exception {

		MockLiferayPortletActionResponse mockLiferayPortletActionResponse =
			new MockLiferayPortletActionResponse();

		_mvcActionCommand.processAction(
			_createMockLiferayPortletActionRequest(publishDate, actionName),
			mockLiferayPortletActionResponse);

		JSONObject jsonObject = _getJSONObject(
			mockLiferayPortletActionResponse);

		Assert.assertTrue(jsonObject.toString(), jsonObject.has("redirect"));

		CTCollection ctCollection = _ctCollectionLocalService.getCTCollection(
			_ctCollection.getCtCollectionId());

		Assert.assertEquals(publishDate, ctCollection.getScheduledDate());
		Assert.assertEquals(
			WorkflowConstants.STATUS_SCHEDULED, ctCollection.getStatus());

		ScheduledPublishInfo scheduledPublishInfo =
			_publishScheduler.getScheduledPublishInfo(ctCollection);

		Assert.assertEquals(publishDate, scheduledPublishInfo.getStartDate());
	}

	private CTCollection _ctCollection;

	@Inject
	private CTCollectionLocalService _ctCollectionLocalService;

	@Inject
	private JSONFactory _jsonFactory;

	@Inject(filter = "mvc.command.name=/change_tracking/schedule_publication")
	private MVCActionCommand _mvcActionCommand;

	@Inject
	private PublishScheduler _publishScheduler;

}