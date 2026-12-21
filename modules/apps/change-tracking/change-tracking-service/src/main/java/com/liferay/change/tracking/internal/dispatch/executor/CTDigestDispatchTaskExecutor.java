/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.change.tracking.internal.dispatch.executor;

import com.liferay.change.tracking.configuration.CTNotificationConfiguration;
import com.liferay.change.tracking.constants.CTNotificationConstants;
import com.liferay.change.tracking.internal.notification.CTEmailNotificationSender;
import com.liferay.change.tracking.internal.notification.CTUserNotificationSender;
import com.liferay.change.tracking.model.CTCollection;
import com.liferay.change.tracking.service.CTCollectionLocalService;
import com.liferay.change.tracking.service.CTEntryLocalService;
import com.liferay.dispatch.executor.BaseDispatchTaskExecutor;
import com.liferay.dispatch.executor.DispatchTaskExecutor;
import com.liferay.dispatch.executor.DispatchTaskExecutorOutput;
import com.liferay.dispatch.model.DispatchTrigger;
import com.liferay.petra.string.StringBundler;
import com.liferay.portal.configuration.module.configuration.ConfigurationProvider;
import com.liferay.portal.kernel.dao.orm.ActionableDynamicQuery;
import com.liferay.portal.kernel.dao.orm.DynamicQuery;
import com.liferay.portal.kernel.dao.orm.RestrictionsFactoryUtil;
import com.liferay.portal.kernel.language.Language;
import com.liferay.portal.kernel.model.User;
import com.liferay.portal.kernel.service.UserLocalService;
import com.liferay.portal.kernel.util.DateFormatFactoryUtil;
import com.liferay.portal.kernel.util.HashMapBuilder;
import com.liferay.portal.kernel.util.HtmlUtil;
import com.liferay.portal.kernel.util.Time;
import com.liferay.portal.kernel.workflow.WorkflowConstants;

import java.text.DateFormat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

/**
 * @author David Truong
 */
@Component(
	property = {
		"dispatch.task.executor.name=" + CTDigestDispatchTaskExecutor.KEY,
		"dispatch.task.executor.type=" + CTDigestDispatchTaskExecutor.KEY
	},
	service = DispatchTaskExecutor.class
)
public class CTDigestDispatchTaskExecutor extends BaseDispatchTaskExecutor {

	public static final String KEY = "publications-activity-digest";

	@Override
	public void doExecute(
			DispatchTrigger dispatchTrigger,
			DispatchTaskExecutorOutput dispatchTaskExecutorOutput)
		throws Exception {

		long companyId = dispatchTrigger.getCompanyId();

		CTNotificationConfiguration ctNotificationConfiguration =
			_configurationProvider.getCompanyConfiguration(
				CTNotificationConfiguration.class, companyId);

		if (!ctNotificationConfiguration.digestEmailEnabled()) {
			return;
		}

		Date now = new Date();

		Date endDate = new Date(now.getTime() + Time.DAY);
		Date startDate = new Date(now.getTime() - Time.DAY);

		Map<Long, Long> changesCounts = new HashMap<>();
		Map<Long, List<CTCollection>> userCTCollections = new LinkedHashMap<>();

		ActionableDynamicQuery actionableDynamicQuery =
			_ctCollectionLocalService.getActionableDynamicQuery();

		actionableDynamicQuery.setAddCriteriaMethod(
			dynamicQuery -> {
				dynamicQuery.add(
					RestrictionsFactoryUtil.ne(
						"status", WorkflowConstants.STATUS_EXPIRED));
				dynamicQuery.add(
					RestrictionsFactoryUtil.or(
						RestrictionsFactoryUtil.ne(
							"status", WorkflowConstants.STATUS_APPROVED),
						RestrictionsFactoryUtil.ge("statusDate", startDate)));
			});
		actionableDynamicQuery.setCompanyId(companyId);
		actionableDynamicQuery.setPerformActionMethod(
			(CTCollection ctCollection) -> {
				if (!_hasActivity(
						changesCounts, ctCollection, endDate, startDate)) {

					return;
				}

				for (long userId :
						_ctUserNotificationSender.getCollaboratorUserIds(
							ctCollection)) {

					List<CTCollection> ctCollections =
						userCTCollections.computeIfAbsent(
							userId, key -> new ArrayList<>());

					ctCollections.add(ctCollection);
				}
			});

		actionableDynamicQuery.performActions();

		for (Map.Entry<Long, List<CTCollection>> entry :
				userCTCollections.entrySet()) {

			User user = _userLocalService.fetchUser(entry.getKey());

			if (user == null) {
				continue;
			}

			_ctEmailNotificationSender.sendEmail(
				companyId, ctNotificationConfiguration.digestEmailBody(),
				ctNotificationConfiguration.digestEmailSubject(),
				CTNotificationConstants.NOTIFICATION_TYPE_DIGEST,
				user.getUserId(), Collections.emptyMap(),
				HashMapBuilder.put(
					"[$PUBLICATION_ACTIVITY$]",
					_getPublicationActivity(
						changesCounts, entry.getValue(), user)
				).build());
		}
	}

	@Override
	public String getName() {
		return KEY;
	}

	@Override
	public boolean isHiddenInUI() {
		return true;
	}

	private String _getMessage(
		Map<Long, Long> changesCounts, CTCollection ctCollection, User user) {

		Locale locale = user.getLocale();

		String ctCollectionName = HtmlUtil.escape(ctCollection.getName());

		if (ctCollection.getStatus() == WorkflowConstants.STATUS_APPROVED) {
			return _language.format(
				locale, "x-was-published-successfully",
				new Object[] {ctCollectionName}, false);
		}

		if (ctCollection.getStatus() == WorkflowConstants.STATUS_SCHEDULED) {
			DateFormat dateFormat = DateFormatFactoryUtil.getDateTime(
				locale, user.getTimeZone());

			return _language.format(
				locale, "x-is-scheduled-to-be-published-on-x",
				new Object[] {
					ctCollectionName,
					dateFormat.format(ctCollection.getScheduledDate())
				},
				false);
		}

		return _language.format(
			locale, "x-has-x-new-changes",
			new Object[] {
				ctCollectionName,
				changesCounts.get(ctCollection.getCtCollectionId())
			},
			false);
	}

	private String _getPublicationActivity(
			Map<Long, Long> changesCounts, List<CTCollection> ctCollections,
			User user)
		throws Exception {

		StringBundler sb = new StringBundler((ctCollections.size() * 5) + 2);

		sb.append("<ul>");

		for (CTCollection ctCollection : ctCollections) {
			sb.append("<li><a href=\"");
			sb.append(
				HtmlUtil.escapeHREF(
					_ctEmailNotificationSender.getPublicationURL(
						ctCollection)));
			sb.append("\">");
			sb.append(_getMessage(changesCounts, ctCollection, user));
			sb.append("</a></li>");
		}

		sb.append("</ul>");

		return sb.toString();
	}

	private boolean _hasActivity(
		Map<Long, Long> changesCounts, CTCollection ctCollection, Date endDate,
		Date startDate) {

		if (ctCollection.getStatus() == WorkflowConstants.STATUS_APPROVED) {
			Date statusDate = ctCollection.getStatusDate();

			if ((statusDate != null) && !statusDate.before(startDate)) {
				return true;
			}

			return false;
		}

		if (ctCollection.getStatus() == WorkflowConstants.STATUS_SCHEDULED) {
			Date scheduledDate = ctCollection.getScheduledDate();

			if ((scheduledDate != null) && scheduledDate.before(endDate)) {
				return true;
			}

			return false;
		}

		DynamicQuery dynamicQuery = _ctEntryLocalService.dynamicQuery();

		dynamicQuery.add(
			RestrictionsFactoryUtil.eq(
				"ctCollectionId", ctCollection.getCtCollectionId()));
		dynamicQuery.add(RestrictionsFactoryUtil.ge("modifiedDate", startDate));

		long changesCount = _ctEntryLocalService.dynamicQueryCount(
			dynamicQuery);

		if (changesCount == 0) {
			return false;
		}

		changesCounts.put(ctCollection.getCtCollectionId(), changesCount);

		return true;
	}

	@Reference
	private ConfigurationProvider _configurationProvider;

	@Reference
	private CTCollectionLocalService _ctCollectionLocalService;

	@Reference
	private CTEmailNotificationSender _ctEmailNotificationSender;

	@Reference
	private CTEntryLocalService _ctEntryLocalService;

	@Reference
	private CTUserNotificationSender _ctUserNotificationSender;

	@Reference
	private Language _language;

	@Reference
	private UserLocalService _userLocalService;

}
