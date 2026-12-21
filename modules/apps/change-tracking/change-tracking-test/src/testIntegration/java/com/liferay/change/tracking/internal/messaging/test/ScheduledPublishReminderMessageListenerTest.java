/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.change.tracking.internal.messaging.test;

import com.liferay.arquillian.extension.junit.bridge.junit.Arquillian;
import com.liferay.change.tracking.configuration.CTNotificationConfiguration;
import com.liferay.change.tracking.constants.CTDestinationNames;
import com.liferay.change.tracking.constants.CTNotificationConstants;
import com.liferay.change.tracking.constants.CTPortletKeys;
import com.liferay.change.tracking.model.CTCollection;
import com.liferay.change.tracking.scheduler.PublishScheduler;
import com.liferay.change.tracking.service.CTCollectionLocalService;
import com.liferay.journal.test.util.JournalTestUtil;
import com.liferay.petra.lang.SafeCloseable;
import com.liferay.petra.string.StringBundler;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.configuration.test.util.CompanyConfigurationTemporarySwapper;
import com.liferay.portal.kernel.change.tracking.CTCollectionThreadLocal;
import com.liferay.portal.kernel.json.JSONFactory;
import com.liferay.portal.kernel.json.JSONObject;
import com.liferay.portal.kernel.messaging.Message;
import com.liferay.portal.kernel.messaging.MessageListener;
import com.liferay.portal.kernel.model.User;
import com.liferay.portal.kernel.model.UserNotificationEvent;
import com.liferay.portal.kernel.notifications.UserNotificationFeedEntry;
import com.liferay.portal.kernel.notifications.UserNotificationHandler;
import com.liferay.portal.kernel.scheduler.SchedulerEngineHelper;
import com.liferay.portal.kernel.scheduler.StorageType;
import com.liferay.portal.kernel.scheduler.messaging.SchedulerResponse;
import com.liferay.portal.kernel.service.ServiceContext;
import com.liferay.portal.kernel.test.rule.AggregateTestRule;
import com.liferay.portal.kernel.test.util.RandomTestUtil;
import com.liferay.portal.kernel.test.util.ServiceContextTestUtil;
import com.liferay.portal.kernel.test.util.TestPropsValues;
import com.liferay.portal.kernel.test.util.UserNotificationEventTestUtil;
import com.liferay.portal.kernel.test.util.UserTestUtil;
import com.liferay.portal.kernel.util.HashMapDictionaryBuilder;
import com.liferay.portal.kernel.util.Time;
import com.liferay.portal.test.mail.MailMessage;
import com.liferay.portal.test.mail.MailServiceTestUtil;
import com.liferay.portal.test.rule.Inject;
import com.liferay.portal.test.rule.LiferayIntegrationTestRule;
import com.liferay.portal.test.rule.PermissionCheckerMethodTestRule;
import com.liferay.portal.test.rule.SynchronousMailTestRule;

import java.util.Date;
import java.util.List;
import java.util.Objects;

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
public class ScheduledPublishReminderMessageListenerTest {

	@ClassRule
	@Rule
	public static final AggregateTestRule aggregateTestRule =
		new AggregateTestRule(
			new LiferayIntegrationTestRule(),
			PermissionCheckerMethodTestRule.INSTANCE,
			SynchronousMailTestRule.INSTANCE);

	@Before
	public void setUp() throws Exception {
		_user = UserTestUtil.addUser();

		_ctCollection = _ctCollectionLocalService.addCTCollection(
			null, TestPropsValues.getCompanyId(), _user.getUserId(), 0,
			RandomTestUtil.randomString(), null);

		try (SafeCloseable safeCloseable =
				CTCollectionThreadLocal.setCTCollectionIdWithSafeCloseable(
					_ctCollection.getCtCollectionId())) {

			JournalTestUtil.addArticle(
				TestPropsValues.getGroupId(), RandomTestUtil.randomString(),
				StringPool.BLANK);
		}
	}

	@Test
	public void testDoReceive() throws Exception {
		Date date = new Date(System.currentTimeMillis() + (Time.HOUR * 2));

		_publishScheduler.schedulePublish(
			_ctCollection.getCtCollectionId(), TestPropsValues.getUserId(),
			date);

		try {
			SchedulerResponse schedulerResponse = _getSchedulerResponse();

			Assert.assertNotNull(schedulerResponse);
			Assert.assertEquals(
				Time.getShortTimestamp(new Date(date.getTime() - Time.HOUR)),
				Time.getShortTimestamp(
					_schedulerEngineHelper.getStartDate(schedulerResponse)));

			_messageListener.receive(schedulerResponse.getMessage());

			UserNotificationEvent userNotificationEvent =
				_getUserNotificationEvent();

			Assert.assertNotNull(userNotificationEvent);

			ServiceContext serviceContext =
				ServiceContextTestUtil.getServiceContext();

			serviceContext.setRequest(new MockHttpServletRequest());

			UserNotificationFeedEntry userNotificationFeedEntry =
				_userNotificationHandler.interpret(
					userNotificationEvent, serviceContext);

			String body = userNotificationFeedEntry.getBody();

			Assert.assertTrue(
				body,
				body.startsWith(
					_ctCollection.getName() +
						" is scheduled to be published on "));

			List<MailMessage> mailMessages =
				MailServiceTestUtil.getMailMessages(
					"To",
					StringBundler.concat(
						_user.getFullName(), " <", _user.getEmailAddress(),
						">"));

			Assert.assertEquals(
				mailMessages.toString(), 1, mailMessages.size());
		}
		finally {
			_publishScheduler.unschedulePublish(
				_ctCollection.getCtCollectionId());
		}

		Assert.assertNull(_getSchedulerResponse());
	}

	@Test
	public void testDoReceiveAfterUnschedulePublish() throws Exception {
		_publishScheduler.schedulePublish(
			_ctCollection.getCtCollectionId(), TestPropsValues.getUserId(),
			new Date(System.currentTimeMillis() + (Time.HOUR * 2)));

		SchedulerResponse schedulerResponse = _getSchedulerResponse();

		Assert.assertNotNull(schedulerResponse);

		Message message = schedulerResponse.getMessage();

		_publishScheduler.unschedulePublish(_ctCollection.getCtCollectionId());

		_messageListener.receive(message);

		Assert.assertNull(_getUserNotificationEvent());
	}

	@Test
	public void testSchedulePublishWithLeadTimeDisabled() throws Exception {
		try (CompanyConfigurationTemporarySwapper
				companyConfigurationTemporarySwapper =
					new CompanyConfigurationTemporarySwapper(
						TestPropsValues.getCompanyId(),
						CTNotificationConfiguration.class.getName(),
						HashMapDictionaryBuilder.<String, Object>put(
							"scheduledPublicationReminderLeadTime", 0
						).build())) {

			_publishScheduler.schedulePublish(
				_ctCollection.getCtCollectionId(), TestPropsValues.getUserId(),
				new Date(System.currentTimeMillis() + (Time.HOUR * 2)));
		}

		try {
			Assert.assertNull(_getSchedulerResponse());
		}
		finally {
			_publishScheduler.unschedulePublish(
				_ctCollection.getCtCollectionId());
		}
	}

	private SchedulerResponse _getSchedulerResponse() throws Exception {
		return _schedulerEngineHelper.getScheduledJob(
			StringBundler.concat(
				_ctCollection.getCtCollectionId(), StringPool.AT,
				_ctCollection.getCompanyId()),
			CTDestinationNames.CT_COLLECTION_SCHEDULED_PUBLISH_REMINDER,
			StorageType.PERSISTED);
	}

	private UserNotificationEvent _getUserNotificationEvent()
		throws Exception {

		for (UserNotificationEvent userNotificationEvent :
				UserNotificationEventTestUtil.getUserNotificationEvents(
					_user.getUserId())) {

			if (!Objects.equals(
					CTPortletKeys.PUBLICATIONS,
					userNotificationEvent.getType())) {

				continue;
			}

			JSONObject jsonObject = _jsonFactory.createJSONObject(
				userNotificationEvent.getPayload());

			if ((jsonObject.getLong("ctCollectionId") ==
					_ctCollection.getCtCollectionId()) &&
				(jsonObject.getInt("notificationType") ==
					CTNotificationConstants.
						NOTIFICATION_TYPE_SCHEDULED_PUBLICATION_REMINDER)) {

				return userNotificationEvent;
			}
		}

		return null;
	}

	private CTCollection _ctCollection;

	@Inject
	private CTCollectionLocalService _ctCollectionLocalService;

	@Inject
	private JSONFactory _jsonFactory;

	@Inject(
		filter = "destination.name=" + CTDestinationNames.CT_COLLECTION_SCHEDULED_PUBLISH_REMINDER
	)
	private MessageListener _messageListener;

	@Inject
	private PublishScheduler _publishScheduler;

	@Inject
	private SchedulerEngineHelper _schedulerEngineHelper;

	private User _user;

	@Inject(filter = "jakarta.portlet.name=" + CTPortletKeys.PUBLICATIONS)
	private UserNotificationHandler _userNotificationHandler;

}
