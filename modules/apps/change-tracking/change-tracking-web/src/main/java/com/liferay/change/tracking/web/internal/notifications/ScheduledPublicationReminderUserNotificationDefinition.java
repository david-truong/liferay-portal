/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.change.tracking.web.internal.notifications;

import com.liferay.change.tracking.constants.CTNotificationConstants;
import com.liferay.change.tracking.constants.CTPortletKeys;
import com.liferay.portal.kernel.model.UserNotificationDeliveryConstants;
import com.liferay.portal.kernel.notifications.UserNotificationDefinition;
import com.liferay.portal.kernel.notifications.UserNotificationDeliveryType;

import org.osgi.service.component.annotations.Component;

/**
 * @author David Truong
 */
@Component(
	property = "jakarta.portlet.name=" + CTPortletKeys.PUBLICATIONS,
	service = UserNotificationDefinition.class
)
public class ScheduledPublicationReminderUserNotificationDefinition
	extends UserNotificationDefinition {

	public ScheduledPublicationReminderUserNotificationDefinition() {
		super(
			CTPortletKeys.PUBLICATIONS, 0,
			CTNotificationConstants.
				NOTIFICATION_TYPE_SCHEDULED_PUBLICATION_REMINDER,
			"receive-a-notification-before-a-scheduled-publication-is-" +
				"published");

		addUserNotificationDeliveryType(
			new UserNotificationDeliveryType(
				"email", UserNotificationDeliveryConstants.TYPE_EMAIL, true,
				true));
		addUserNotificationDeliveryType(
			new UserNotificationDeliveryType(
				"website", UserNotificationDeliveryConstants.TYPE_WEBSITE, true,
				true));
	}

}
