/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.change.tracking.internal.notification;

import com.liferay.change.tracking.configuration.CTCollectionEmailConfiguration;
import com.liferay.change.tracking.constants.CTPortletKeys;
import com.liferay.change.tracking.model.CTCollection;
import com.liferay.petra.lang.SafeCloseable;
import com.liferay.portal.configuration.module.configuration.ConfigurationProvider;
import com.liferay.portal.kernel.exception.PortalException;
import com.liferay.portal.kernel.model.Company;
import com.liferay.portal.kernel.model.User;
import com.liferay.portal.kernel.model.UserNotificationDeliveryConstants;
import com.liferay.portal.kernel.notifications.UserNotificationManagerUtil;
import com.liferay.portal.kernel.security.auth.CompanyThreadLocal;
import com.liferay.portal.kernel.service.CompanyLocalService;
import com.liferay.portal.kernel.service.UserLocalService;
import com.liferay.portal.kernel.settings.LocalizedValuesMap;
import com.liferay.portal.kernel.util.HttpComponentsUtil;
import com.liferay.portal.kernel.util.Localization;
import com.liferay.portal.kernel.util.Portal;
import com.liferay.portal.kernel.util.PrefsPropsUtil;
import com.liferay.portal.kernel.util.PropsKeys;
import com.liferay.portal.kernel.util.SubscriptionSender;
import com.liferay.portal.kernel.util.Validator;

import java.util.Map;

import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

/**
 * @author David Truong
 */
@Component(service = CTEmailNotificationSender.class)
public class CTEmailNotificationSender {

	public String getPublicationURL(CTCollection ctCollection)
		throws PortalException {

		Company company = _companyLocalService.getCompany(
			ctCollection.getCompanyId());

		String publicationURL = _portal.getControlPanelFullURL(
			company.getGroupId(), CTPortletKeys.PUBLICATIONS, null);

		String namespace = _portal.getPortletNamespace(
			CTPortletKeys.PUBLICATIONS);

		publicationURL = HttpComponentsUtil.addParameter(
			publicationURL, namespace + "mvcRenderCommandName",
			"/change_tracking/view_changes");

		return HttpComponentsUtil.addParameter(
			publicationURL, namespace + "ctCollectionId",
			ctCollection.getCtCollectionId());
	}

	public void sendEmail(
			long companyId, LocalizedValuesMap bodyLocalizedValuesMap,
			LocalizedValuesMap subjectLocalizedValuesMap, int notificationType,
			long userId, Map<String, Object> contextAttributes,
			Map<String, String> htmlContextAttributes)
		throws PortalException {

		if (!UserNotificationManagerUtil.isDeliver(
				userId, CTPortletKeys.PUBLICATIONS, 0, notificationType,
				UserNotificationDeliveryConstants.TYPE_EMAIL)) {

			return;
		}

		User user = _userLocalService.fetchUser(userId);

		if ((user == null) || !user.isActive()) {
			return;
		}

		CTCollectionEmailConfiguration ctCollectionEmailConfiguration =
			_configurationProvider.getCompanyConfiguration(
				CTCollectionEmailConfiguration.class, companyId);

		String fromAddress = ctCollectionEmailConfiguration.emailFromAddress();

		if (Validator.isNull(fromAddress)) {
			fromAddress = PrefsPropsUtil.getString(
				companyId, PropsKeys.ADMIN_EMAIL_FROM_ADDRESS);
		}

		String fromName = ctCollectionEmailConfiguration.emailFromName();

		if (Validator.isNull(fromName)) {
			fromName = PrefsPropsUtil.getString(
				companyId, PropsKeys.ADMIN_EMAIL_FROM_NAME);
		}

		SubscriptionSender subscriptionSender = new SubscriptionSender();

		subscriptionSender.setContextAttributes(
			"[$FROM_ADDRESS$]", fromAddress, "[$FROM_NAME$]", fromName,
			"[$TO_NAME$]", user.getFullName());

		for (Map.Entry<String, Object> entry : contextAttributes.entrySet()) {
			subscriptionSender.setContextAttribute(
				entry.getKey(), entry.getValue());
		}

		for (Map.Entry<String, String> entry :
				htmlContextAttributes.entrySet()) {

			subscriptionSender.setContextAttribute(
				entry.getKey(), entry.getValue(), false);
		}

		subscriptionSender.setFrom(fromAddress, fromName);
		subscriptionSender.setHtmlFormat(true);
		subscriptionSender.setLocalizedBodyMap(
			_localization.getMap(bodyLocalizedValuesMap));
		subscriptionSender.setLocalizedSubjectMap(
			_localization.getMap(subjectLocalizedValuesMap));
		subscriptionSender.setMailId(
			"ct_notification", notificationType, userId);
		subscriptionSender.setNotificationType(notificationType);
		subscriptionSender.setUniqueMailId(true);

		subscriptionSender.addRuntimeSubscribers(
			user.getEmailAddress(), user.getFullName());

		try (SafeCloseable safeCloseable =
				CompanyThreadLocal.setCompanyIdWithSafeCloseable(companyId)) {

			subscriptionSender.flushNotificationsAsync();
		}
	}

	@Reference
	private CompanyLocalService _companyLocalService;

	@Reference
	private ConfigurationProvider _configurationProvider;

	@Reference
	private Localization _localization;

	@Reference
	private Portal _portal;

	@Reference
	private UserLocalService _userLocalService;

}
