/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.change.tracking.web.internal.notifications;

import com.liferay.change.tracking.constants.CTPortletKeys;
import com.liferay.change.tracking.model.CTCollection;
import com.liferay.change.tracking.service.CTCollectionLocalService;
import com.liferay.portal.kernel.json.JSONFactory;
import com.liferay.portal.kernel.json.JSONObject;
import com.liferay.portal.kernel.language.Language;
import com.liferay.portal.kernel.model.UserNotificationEvent;
import com.liferay.portal.kernel.notifications.BaseUserNotificationHandler;
import com.liferay.portal.kernel.portlet.url.builder.PortletURLBuilder;
import com.liferay.portal.kernel.service.ServiceContext;
import com.liferay.portal.kernel.service.UserNotificationEventLocalService;
import com.liferay.portal.kernel.util.DateFormatFactoryUtil;
import com.liferay.portal.kernel.util.Portal;

import jakarta.portlet.PortletRequest;

import java.text.DateFormat;

import java.util.Date;

/**
 * @author David Truong
 */
public class ScheduledPublicationReminderUserNotificationHandler
	extends BaseUserNotificationHandler {

	public ScheduledPublicationReminderUserNotificationHandler(
		CTCollectionLocalService ctCollectionLocalService,
		JSONFactory jsonFactory, Language language, Portal portal,
		UserNotificationEventLocalService userNotificationEventLocalService) {

		_ctCollectionLocalService = ctCollectionLocalService;
		_jsonFactory = jsonFactory;
		_language = language;
		_portal = portal;
		_userNotificationEventLocalService = userNotificationEventLocalService;

		setPortletId(CTPortletKeys.PUBLICATIONS);
	}

	@Override
	protected String getBody(
			UserNotificationEvent userNotificationEvent,
			ServiceContext serviceContext)
		throws Exception {

		JSONObject jsonObject = _jsonFactory.createJSONObject(
			userNotificationEvent.getPayload());

		CTCollection ctCollection = _ctCollectionLocalService.fetchCTCollection(
			jsonObject.getLong("ctCollectionId"));

		if (ctCollection == null) {
			_userNotificationEventLocalService.deleteUserNotificationEvent(
				userNotificationEvent.getUserNotificationEventId());

			return null;
		}

		DateFormat dateFormat = DateFormatFactoryUtil.getDateTime(
			serviceContext.getLocale(), serviceContext.getTimeZone());

		return _language.format(
			serviceContext.getLocale(), "x-is-scheduled-to-be-published-on-x",
			new Object[] {
				jsonObject.getString("ctCollectionName"),
				dateFormat.format(
					new Date(jsonObject.getLong("scheduledDate")))
			},
			false);
	}

	@Override
	protected String getLink(
			UserNotificationEvent userNotificationEvent,
			ServiceContext serviceContext)
		throws Exception {

		JSONObject jsonObject = _jsonFactory.createJSONObject(
			userNotificationEvent.getPayload());

		return PortletURLBuilder.create(
			_portal.getControlPanelPortletURL(
				serviceContext.getRequest(), serviceContext.getScopeGroup(),
				CTPortletKeys.PUBLICATIONS, 0, 0, PortletRequest.RENDER_PHASE)
		).setMVCRenderCommandName(
			"/change_tracking/view_changes"
		).setParameter(
			"ctCollectionId", jsonObject.getLong("ctCollectionId")
		).buildString();
	}

	private final CTCollectionLocalService _ctCollectionLocalService;
	private final JSONFactory _jsonFactory;
	private final Language _language;
	private final Portal _portal;
	private final UserNotificationEventLocalService
		_userNotificationEventLocalService;

}
