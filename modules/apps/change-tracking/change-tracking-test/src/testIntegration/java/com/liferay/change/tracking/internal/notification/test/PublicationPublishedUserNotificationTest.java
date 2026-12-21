/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.change.tracking.internal.notification.test;

import com.liferay.arquillian.extension.junit.bridge.junit.Arquillian;
import com.liferay.change.tracking.configuration.CTNotificationConfiguration;
import com.liferay.change.tracking.constants.CTNotificationConstants;
import com.liferay.change.tracking.constants.CTPortletKeys;
import com.liferay.change.tracking.constants.PublicationRoleConstants;
import com.liferay.change.tracking.model.CTCollection;
import com.liferay.change.tracking.service.CTCollectionLocalService;
import com.liferay.change.tracking.service.CTCollectionService;
import com.liferay.journal.test.util.JournalTestUtil;
import com.liferay.petra.lang.SafeCloseable;
import com.liferay.petra.string.StringBundler;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.configuration.test.util.CompanyConfigurationTemporarySwapper;
import com.liferay.portal.kernel.change.tracking.CTCollectionThreadLocal;
import com.liferay.portal.kernel.json.JSONFactory;
import com.liferay.portal.kernel.json.JSONObject;
import com.liferay.portal.kernel.model.Group;
import com.liferay.portal.kernel.model.GroupConstants;
import com.liferay.portal.kernel.model.Role;
import com.liferay.portal.kernel.model.User;
import com.liferay.portal.kernel.model.UserNotificationEvent;
import com.liferay.portal.kernel.model.role.RoleConstants;
import com.liferay.portal.kernel.notifications.UserNotificationFeedEntry;
import com.liferay.portal.kernel.notifications.UserNotificationHandler;
import com.liferay.portal.kernel.service.GroupLocalService;
import com.liferay.portal.kernel.service.RoleLocalService;
import com.liferay.portal.kernel.service.ServiceContext;
import com.liferay.portal.kernel.service.UserGroupRoleLocalService;
import com.liferay.portal.kernel.test.rule.AggregateTestRule;
import com.liferay.portal.kernel.test.util.RandomTestUtil;
import com.liferay.portal.kernel.test.util.RoleTestUtil;
import com.liferay.portal.kernel.test.util.ServiceContextTestUtil;
import com.liferay.portal.kernel.test.util.TestPropsValues;
import com.liferay.portal.kernel.test.util.UserNotificationEventTestUtil;
import com.liferay.portal.kernel.test.util.UserTestUtil;
import com.liferay.portal.kernel.util.HashMapDictionaryBuilder;
import com.liferay.portal.test.mail.MailMessage;
import com.liferay.portal.test.mail.MailServiceTestUtil;
import com.liferay.portal.test.rule.Inject;
import com.liferay.portal.test.rule.LiferayIntegrationTestRule;
import com.liferay.portal.test.rule.PermissionCheckerMethodTestRule;
import com.liferay.portal.test.rule.SynchronousMailTestRule;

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
public class PublicationPublishedUserNotificationTest {

	@ClassRule
	@Rule
	public static final AggregateTestRule aggregateTestRule =
		new AggregateTestRule(
			new LiferayIntegrationTestRule(),
			PermissionCheckerMethodTestRule.INSTANCE,
			SynchronousMailTestRule.INSTANCE);

	@Before
	public void setUp() throws Exception {
		_ownerUser = UserTestUtil.addUser();

		_ctCollection = _ctCollectionLocalService.addCTCollection(
			null, TestPropsValues.getCompanyId(), _ownerUser.getUserId(), 0,
			RandomTestUtil.randomString(), null);

		try (SafeCloseable safeCloseable =
				CTCollectionThreadLocal.setCTCollectionIdWithSafeCloseable(
					_ctCollection.getCtCollectionId())) {

			JournalTestUtil.addArticle(
				TestPropsValues.getGroupId(), RandomTestUtil.randomString(),
				StringPool.BLANK);
		}

		_viewerUser = UserTestUtil.addUser();

		Group group = _groupLocalService.addGroup(
			StringPool.BLANK, TestPropsValues.getUserId(),
			GroupConstants.DEFAULT_PARENT_GROUP_ID,
			CTCollection.class.getName(), _ctCollection.getCtCollectionId(),
			GroupConstants.DEFAULT_LIVE_GROUP_ID,
			RandomTestUtil.randomLocaleStringMap(), null,
			GroupConstants.TYPE_SITE_OPEN, null, false,
			GroupConstants.DEFAULT_MEMBERSHIP_RESTRICTION, null, false, false,
			true, null);

		Role role = _roleLocalService.fetchRole(
			_viewerUser.getCompanyId(), PublicationRoleConstants.NAME_VIEWER);

		if (role == null) {
			role = RoleTestUtil.addRole(
				PublicationRoleConstants.NAME_VIEWER,
				RoleConstants.TYPE_PUBLICATIONS);
		}

		_userGroupRoleLocalService.addUserGroupRole(
			_viewerUser.getUserId(), group.getGroupId(), role.getRoleId());
	}

	@Test
	public void testPublishNotifiesCollaborators() throws Exception {
		_ctCollectionService.publishCTCollection(
			TestPropsValues.getUserId(), _ctCollection.getCtCollectionId());

		for (User user : new User[] {_ownerUser, _viewerUser}) {
			UserNotificationEvent userNotificationEvent =
				_getUserNotificationEvent(user.getUserId());

			Assert.assertNotNull(userNotificationEvent);

			ServiceContext serviceContext =
				ServiceContextTestUtil.getServiceContext();

			serviceContext.setRequest(new MockHttpServletRequest());

			UserNotificationFeedEntry userNotificationFeedEntry =
				_userNotificationHandler.interpret(
					userNotificationEvent, serviceContext);

			Assert.assertEquals(
				_ctCollection.getName() + " was published successfully.",
				userNotificationFeedEntry.getBody());

			List<MailMessage> mailMessages = _getMailMessages(user);

			Assert.assertEquals(
				mailMessages.toString(), 1, mailMessages.size());

			MailMessage mailMessage = mailMessages.get(0);

			String body = mailMessage.getBody();

			Assert.assertTrue(body, body.contains(_ctCollection.getName()));
		}
	}

	@Test
	public void testPublishWithPublishedEmailDisabled() throws Exception {
		try (CompanyConfigurationTemporarySwapper
				companyConfigurationTemporarySwapper =
					new CompanyConfigurationTemporarySwapper(
						TestPropsValues.getCompanyId(),
						CTNotificationConfiguration.class.getName(),
						HashMapDictionaryBuilder.<String, Object>put(
							"publishedEmailEnabled", false
						).build())) {

			_ctCollectionService.publishCTCollection(
				TestPropsValues.getUserId(),
				_ctCollection.getCtCollectionId());
		}

		Assert.assertNotNull(
			_getUserNotificationEvent(_ownerUser.getUserId()));

		List<MailMessage> mailMessages = _getMailMessages(_ownerUser);

		Assert.assertTrue(mailMessages.toString(), mailMessages.isEmpty());
	}

	private List<MailMessage> _getMailMessages(User user) {
		return MailServiceTestUtil.getMailMessages(
			"To",
			StringBundler.concat(
				user.getFullName(), " <", user.getEmailAddress(), ">"));
	}

	private UserNotificationEvent _getUserNotificationEvent(long userId)
		throws Exception {

		for (UserNotificationEvent userNotificationEvent :
				UserNotificationEventTestUtil.getUserNotificationEvents(
					userId)) {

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
					CTNotificationConstants.NOTIFICATION_TYPE_PUBLISHED)) {

				return userNotificationEvent;
			}
		}

		return null;
	}

	private CTCollection _ctCollection;

	@Inject
	private CTCollectionLocalService _ctCollectionLocalService;

	@Inject
	private CTCollectionService _ctCollectionService;

	@Inject
	private GroupLocalService _groupLocalService;

	@Inject
	private JSONFactory _jsonFactory;

	private User _ownerUser;

	@Inject
	private RoleLocalService _roleLocalService;

	@Inject
	private UserGroupRoleLocalService _userGroupRoleLocalService;

	@Inject(filter = "jakarta.portlet.name=" + CTPortletKeys.PUBLICATIONS)
	private UserNotificationHandler _userNotificationHandler;

	private User _viewerUser;

}
