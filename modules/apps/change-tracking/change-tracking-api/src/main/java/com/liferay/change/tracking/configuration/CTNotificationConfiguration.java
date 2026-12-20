/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.change.tracking.configuration;

import aQute.bnd.annotation.metatype.Meta;

import com.liferay.portal.configuration.metatype.annotations.ExtendedObjectClassDefinition;
import com.liferay.portal.kernel.settings.LocalizedValuesMap;

/**
 * @author David Truong
 */
@ExtendedObjectClassDefinition(
	category = "publications",
	scope = ExtendedObjectClassDefinition.Scope.COMPANY, strictScope = true
)
@Meta.OCD(
	id = "com.liferay.change.tracking.configuration.CTNotificationConfiguration",
	localization = "content/Language",
	name = "publications-notification-configuration-name"
)
public interface CTNotificationConfiguration {

	@Meta.AD(
		deflt = "${resource:com/liferay/change/tracking/dependencies/email_change_tracking_collection_digest_body.tmpl}",
		description = "digest-email-body-description",
		name = "digest-email-body", required = false
	)
	public LocalizedValuesMap digestEmailBody();

	@Meta.AD(
		deflt = "false", description = "digest-email-enabled-description",
		name = "digest-email-enabled", required = false
	)
	public boolean digestEmailEnabled();

	@Meta.AD(
		deflt = "${resource:com/liferay/change/tracking/dependencies/email_change_tracking_collection_digest_subject.tmpl}",
		description = "digest-email-subject-description",
		name = "digest-email-subject", required = false
	)
	public LocalizedValuesMap digestEmailSubject();

	@Meta.AD(
		deflt = "${resource:com/liferay/change/tracking/dependencies/email_change_tracking_collection_published_body.tmpl}",
		description = "published-email-body-description",
		name = "published-email-body", required = false
	)
	public LocalizedValuesMap publishedEmailBody();

	@Meta.AD(
		deflt = "true", description = "published-email-enabled-description",
		name = "published-email-enabled", required = false
	)
	public boolean publishedEmailEnabled();

	@Meta.AD(
		deflt = "${resource:com/liferay/change/tracking/dependencies/email_change_tracking_collection_published_subject.tmpl}",
		description = "published-email-subject-description",
		name = "published-email-subject", required = false
	)
	public LocalizedValuesMap publishedEmailSubject();

	@Meta.AD(
		deflt = "${resource:com/liferay/change/tracking/dependencies/email_change_tracking_collection_scheduled_publication_reminder_body.tmpl}",
		description = "scheduled-publication-reminder-email-body-description",
		name = "scheduled-publication-reminder-email-body", required = false
	)
	public LocalizedValuesMap scheduledPublicationReminderEmailBody();

	@Meta.AD(
		deflt = "true",
		description = "scheduled-publication-reminder-email-enabled-description",
		name = "scheduled-publication-reminder-email-enabled", required = false
	)
	public boolean scheduledPublicationReminderEmailEnabled();

	@Meta.AD(
		deflt = "${resource:com/liferay/change/tracking/dependencies/email_change_tracking_collection_scheduled_publication_reminder_subject.tmpl}",
		description = "scheduled-publication-reminder-email-subject-description",
		name = "scheduled-publication-reminder-email-subject", required = false
	)
	public LocalizedValuesMap scheduledPublicationReminderEmailSubject();

	@Meta.AD(
		deflt = "60",
		description = "scheduled-publication-reminder-lead-time-description",
		min = "0", name = "scheduled-publication-reminder-lead-time",
		required = false
	)
	public int scheduledPublicationReminderLeadTime();

}
