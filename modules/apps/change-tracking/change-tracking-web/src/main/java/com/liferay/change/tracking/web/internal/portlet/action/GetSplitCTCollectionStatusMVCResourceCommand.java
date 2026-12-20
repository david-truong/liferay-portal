/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2025-06
 */

package com.liferay.change.tracking.web.internal.portlet.action;

import com.liferay.change.tracking.constants.CTPortletKeys;
import com.liferay.change.tracking.model.CTCollection;
import com.liferay.change.tracking.service.CTCollectionLocalService;
import com.liferay.portal.background.task.model.BackgroundTask;
import com.liferay.portal.background.task.service.BackgroundTaskLocalService;
import com.liferay.portal.kernel.backgroundtask.constants.BackgroundTaskConstants;
import com.liferay.portal.kernel.json.JSONArray;
import com.liferay.portal.kernel.json.JSONFactory;
import com.liferay.portal.kernel.json.JSONObject;
import com.liferay.portal.kernel.json.JSONUtil;
import com.liferay.portal.kernel.language.Language;
import com.liferay.portal.kernel.portlet.JSONPortletResponseUtil;
import com.liferay.portal.kernel.portlet.bridges.mvc.BaseMVCResourceCommand;
import com.liferay.portal.kernel.portlet.bridges.mvc.MVCResourceCommand;
import com.liferay.portal.kernel.portlet.url.builder.PortletURLBuilder;
import com.liferay.portal.kernel.theme.ThemeDisplay;
import com.liferay.portal.kernel.util.ParamUtil;
import com.liferay.portal.kernel.util.Validator;
import com.liferay.portal.kernel.util.WebKeys;

import jakarta.portlet.ResourceRequest;
import jakarta.portlet.ResourceResponse;

import java.util.Objects;

import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

/**
 * @author David Truong
 */
@Component(
	property = {
		"jakarta.portlet.name=" + CTPortletKeys.PUBLICATIONS,
		"mvc.command.name=/change_tracking/get_split_ct_collection_status"
	},
	service = MVCResourceCommand.class
)
public class GetSplitCTCollectionStatusMVCResourceCommand
	extends BaseMVCResourceCommand {

	@Override
	protected void doServeResource(
			ResourceRequest resourceRequest, ResourceResponse resourceResponse)
		throws Exception {

		ThemeDisplay themeDisplay = (ThemeDisplay)resourceRequest.getAttribute(
			WebKeys.THEME_DISPLAY);

		BackgroundTask backgroundTask =
			_backgroundTaskLocalService.fetchBackgroundTask(
				ParamUtil.getLong(resourceRequest, "backgroundTaskId"));

		if ((backgroundTask == null) ||
			(backgroundTask.getUserId() != themeDisplay.getUserId()) ||
			!Objects.equals(
				backgroundTask.getTaskExecutorClassName(),
				"com.liferay.change.tracking.internal.background.task." +
					"CTSplitBackgroundTaskExecutor")) {

			JSONPortletResponseUtil.writeJSON(
				resourceRequest, resourceResponse,
				JSONUtil.put("status", "failed"));

			return;
		}

		if ((backgroundTask.getStatus() ==
				BackgroundTaskConstants.STATUS_NEW) ||
			(backgroundTask.getStatus() ==
				BackgroundTaskConstants.STATUS_IN_PROGRESS) ||
			(backgroundTask.getStatus() ==
				BackgroundTaskConstants.STATUS_QUEUED)) {

			JSONPortletResponseUtil.writeJSON(
				resourceRequest, resourceResponse,
				JSONUtil.put("status", "in-progress"));

			return;
		}

		if ((backgroundTask.getStatus() !=
				BackgroundTaskConstants.STATUS_SUCCESSFUL) ||
			Validator.isNull(backgroundTask.getStatusMessage())) {

			JSONPortletResponseUtil.writeJSON(
				resourceRequest, resourceResponse,
				JSONUtil.put(
					"errorMessage",
					_language.get(
						themeDisplay.getLocale(),
						"the-changes-could-not-be-moved")
				).put(
					"status", "failed"
				));

			return;
		}

		JSONArray resultsJSONArray = _jsonFactory.createJSONArray(
			backgroundTask.getStatusMessage());

		for (int i = 0; i < resultsJSONArray.length(); i++) {
			JSONObject resultJSONObject = resultsJSONArray.getJSONObject(i);

			String error = resultJSONObject.getString("error");

			if (Validator.isNotNull(error)) {
				resultJSONObject.put(
					"errorMessage",
					_language.get(
						themeDisplay.getLocale(), _getErrorLanguageKey(error)));

				continue;
			}

			CTCollection ctCollection =
				_ctCollectionLocalService.fetchCTCollection(
					resultJSONObject.getLong("ctCollectionId"));

			if (ctCollection == null) {
				continue;
			}

			resultJSONObject.put(
				"name", ctCollection.getName()
			).put(
				"publishURL",
				PortletURLBuilder.createRenderURL(
					resourceResponse
				).setMVCRenderCommandName(
					"/change_tracking/view_conflicts"
				).setParameter(
					"ctCollectionId", ctCollection.getCtCollectionId()
				).buildString()
			).put(
				"reviewURL",
				PortletURLBuilder.createRenderURL(
					resourceResponse
				).setMVCRenderCommandName(
					"/change_tracking/view_changes"
				).setParameter(
					"ctCollectionId", ctCollection.getCtCollectionId()
				).buildString()
			);
		}

		JSONPortletResponseUtil.writeJSON(
			resourceRequest, resourceResponse,
			JSONUtil.put(
				"results", resultsJSONArray
			).put(
				"status", "successful"
			));
	}

	private String _getErrorLanguageKey(String error) {
		if (error.equals("conflict")) {
			return "the-changes-could-not-be-moved-because-they-conflict-" +
				"with-production";
		}

		if (error.equals("empty")) {
			return "the-group-did-not-contain-any-changes";
		}

		return "the-changes-could-not-be-moved";
	}

	@Reference
	private BackgroundTaskLocalService _backgroundTaskLocalService;

	@Reference
	private CTCollectionLocalService _ctCollectionLocalService;

	@Reference
	private JSONFactory _jsonFactory;

	@Reference
	private Language _language;

}