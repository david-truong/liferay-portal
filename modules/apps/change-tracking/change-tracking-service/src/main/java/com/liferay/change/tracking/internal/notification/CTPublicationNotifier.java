/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.change.tracking.internal.notification;

import com.liferay.change.tracking.configuration.CTNotificationConfiguration;
import com.liferay.change.tracking.constants.CTDestinationNames;
import com.liferay.change.tracking.constants.CTNotificationConstants;
import com.liferay.change.tracking.constants.CTPublishEventConstants;
import com.liferay.change.tracking.exception.CTPublishConflictException;
import com.liferay.change.tracking.model.CTCollection;
import com.liferay.petra.lang.SafeCloseable;
import com.liferay.portal.configuration.module.configuration.ConfigurationProvider;
import com.liferay.portal.kernel.backgroundtask.BackgroundTask;
import com.liferay.portal.kernel.change.tracking.CTCollectionThreadLocal;
import com.liferay.portal.kernel.exception.PortalException;
import com.liferay.portal.kernel.json.JSONUtil;
import com.liferay.portal.kernel.messaging.Message;
import com.liferay.portal.kernel.messaging.MessageBus;
import com.liferay.portal.kernel.model.User;
import com.liferay.portal.kernel.service.UserLocalService;
import com.liferay.portal.kernel.util.DateFormatFactoryUtil;
import com.liferay.portal.kernel.util.HashMapBuilder;
import com.liferay.portal.kernel.util.HtmlUtil;

import java.text.DateFormat;

import java.util.Collections;
import java.util.Date;
import java.util.Map;

import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

/**
 * @author David Truong
 */
@Component(service = CTPublicationNotifier.class)
public class CTPublicationNotifier {

	public void notifyPublished(CTCollection ctCollection)
		throws PortalException {

		long[] userIds = _ctUserNotificationSender.getCollaboratorUserIds(
			ctCollection);

		_ctUserNotificationSender.sendUserNotificationEvents(
			JSONUtil.put(
				"ctCollectionId", ctCollection.getCtCollectionId()
			).put(
				"ctCollectionName", HtmlUtil.escape(ctCollection.getName())
			).put(
				"notificationType",
				CTNotificationConstants.NOTIFICATION_TYPE_PUBLISHED
			),
			userIds);

		CTNotificationConfiguration ctNotificationConfiguration =
			_configurationProvider.getCompanyConfiguration(
				CTNotificationConfiguration.class, ctCollection.getCompanyId());

		if (!ctNotificationConfiguration.publishedEmailEnabled()) {
			return;
		}

		Map<String, Object> contextAttributes = _getContextAttributes(
			ctCollection);

		for (long userId : userIds) {
			_ctEmailNotificationSender.sendEmail(
				ctCollection.getCompanyId(),
				ctNotificationConfiguration.publishedEmailBody(),
				ctNotificationConfiguration.publishedEmailSubject(),
				CTNotificationConstants.NOTIFICATION_TYPE_PUBLISHED, userId,
				contextAttributes, Collections.emptyMap());
		}
	}

	public void notifyScheduledPublicationReminder(CTCollection ctCollection)
		throws PortalException {

		Date scheduledDate = ctCollection.getScheduledDate();

		if (scheduledDate == null) {
			return;
		}

		long[] userIds = _ctUserNotificationSender.getCollaboratorUserIds(
			ctCollection);

		_ctUserNotificationSender.sendUserNotificationEvents(
			JSONUtil.put(
				"ctCollectionId", ctCollection.getCtCollectionId()
			).put(
				"ctCollectionName", HtmlUtil.escape(ctCollection.getName())
			).put(
				"notificationType",
				CTNotificationConstants.
					NOTIFICATION_TYPE_SCHEDULED_PUBLICATION_REMINDER
			).put(
				"scheduledDate", scheduledDate.getTime()
			),
			userIds);

		CTNotificationConfiguration ctNotificationConfiguration =
			_configurationProvider.getCompanyConfiguration(
				CTNotificationConfiguration.class, ctCollection.getCompanyId());

		if (!ctNotificationConfiguration.
				scheduledPublicationReminderEmailEnabled()) {

			return;
		}

		for (long userId : userIds) {
			User user = _userLocalService.fetchUser(userId);

			if (user == null) {
				continue;
			}

			Map<String, Object> contextAttributes = _getContextAttributes(
				ctCollection);

			DateFormat dateFormat = DateFormatFactoryUtil.getDateTime(
				user.getLocale(), user.getTimeZone());

			contextAttributes.put(
				"[$SCHEDULED_DATE$]", dateFormat.format(scheduledDate));

			_ctEmailNotificationSender.sendEmail(
				ctCollection.getCompanyId(),
				ctNotificationConfiguration.
					scheduledPublicationReminderEmailBody(),
				ctNotificationConfiguration.
					scheduledPublicationReminderEmailSubject(),
				CTNotificationConstants.
					NOTIFICATION_TYPE_SCHEDULED_PUBLICATION_REMINDER,
				userId, contextAttributes, Collections.emptyMap());
		}
	}

	public void sendPublishEvent(
		BackgroundTask backgroundTask, CTCollection ctCollection,
		Exception exception) {

		Message message = new Message();

		message.put(
			CTPublishEventConstants.KEY_BACKGROUND_TASK_ID,
			backgroundTask.getBackgroundTaskId());
		message.put(
			CTPublishEventConstants.KEY_COMPANY_ID,
			ctCollection.getCompanyId());
		message.put(
			CTPublishEventConstants.KEY_CONFLICTS,
			exception instanceof CTPublishConflictException);
		message.put(
			CTPublishEventConstants.KEY_CT_COLLECTION_ID,
			ctCollection.getCtCollectionId());
		message.put(
			CTPublishEventConstants.KEY_CT_COLLECTION_NAME,
			ctCollection.getName());
		message.put(
			CTPublishEventConstants.KEY_EVENT_DATE, System.currentTimeMillis());
		message.put(
			CTPublishEventConstants.KEY_USER_ID, backgroundTask.getUserId());

		if (exception == null) {
			message.put(
				CTPublishEventConstants.KEY_STATUS,
				CTPublishEventConstants.STATUS_SUCCESS);
		}
		else {
			message.put(
				CTPublishEventConstants.KEY_ERROR_MESSAGE,
				exception.getMessage());
			message.put(
				CTPublishEventConstants.KEY_STATUS,
				CTPublishEventConstants.STATUS_FAILURE);
		}

		try (SafeCloseable safeCloseable =
				CTCollectionThreadLocal.setProductionModeWithSafeCloseable()) {

			_messageBus.sendMessage(
				CTDestinationNames.CT_COLLECTION_PUBLISH_EVENT, message);
		}
	}

	private Map<String, Object> _getContextAttributes(
			CTCollection ctCollection)
		throws PortalException {

		return HashMapBuilder.<String, Object>put(
			"[$PUBLICATION_NAME$]", ctCollection.getName()
		).put(
			"[$PUBLICATION_URL$]",
			_ctEmailNotificationSender.getPublicationURL(ctCollection)
		).build();
	}

	@Reference
	private ConfigurationProvider _configurationProvider;

	@Reference
	private CTEmailNotificationSender _ctEmailNotificationSender;

	@Reference
	private CTUserNotificationSender _ctUserNotificationSender;

	@Reference
	private MessageBus _messageBus;

	@Reference
	private UserLocalService _userLocalService;

}
