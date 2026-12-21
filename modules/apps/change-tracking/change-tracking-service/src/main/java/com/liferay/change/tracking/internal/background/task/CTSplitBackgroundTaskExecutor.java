/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2025-06
 */

package com.liferay.change.tracking.internal.background.task;

import com.liferay.change.tracking.helper.CTCollectionSplitHelper;
import com.liferay.portal.kernel.backgroundtask.BackgroundTask;
import com.liferay.portal.kernel.backgroundtask.BackgroundTaskExecutor;
import com.liferay.portal.kernel.backgroundtask.BackgroundTaskResult;
import com.liferay.portal.kernel.backgroundtask.BaseBackgroundTaskExecutor;
import com.liferay.portal.kernel.backgroundtask.constants.BackgroundTaskConstants;
import com.liferay.portal.kernel.backgroundtask.display.BackgroundTaskDisplay;
import com.liferay.portal.kernel.json.JSONArray;
import com.liferay.portal.kernel.json.JSONFactory;
import com.liferay.portal.kernel.util.MapUtil;

import java.io.Serializable;

import java.util.Map;

import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

/**
 * @author David Truong
 */
@Component(
	property = "background.task.executor.class.name=com.liferay.change.tracking.internal.background.task.CTSplitBackgroundTaskExecutor",
	service = BackgroundTaskExecutor.class
)
public class CTSplitBackgroundTaskExecutor extends BaseBackgroundTaskExecutor {

	public CTSplitBackgroundTaskExecutor() {
		setIsolationLevel(BackgroundTaskConstants.ISOLATION_LEVEL_COMPANY);
	}

	@Override
	public BackgroundTaskExecutor clone() {
		return this;
	}

	@Override
	public BackgroundTaskResult execute(BackgroundTask backgroundTask)
		throws Exception {

		Map<String, Serializable> taskContextMap =
			backgroundTask.getTaskContextMap();

		JSONArray resultsJSONArray = _ctCollectionSplitHelper.splitCTCollection(
			backgroundTask.getUserId(),
			MapUtil.getLong(taskContextMap, "ctCollectionId"),
			MapUtil.getBoolean(taskContextMap, "copyCollaborators"),
			_jsonFactory.createJSONArray(
				MapUtil.getString(taskContextMap, "groups")));

		return new BackgroundTaskResult(
			BackgroundTaskConstants.STATUS_SUCCESSFUL,
			resultsJSONArray.toString());
	}

	@Override
	public BackgroundTaskDisplay getBackgroundTaskDisplay(
		BackgroundTask backgroundTask) {

		return null;
	}

	@Reference
	private CTCollectionSplitHelper _ctCollectionSplitHelper;

	@Reference
	private JSONFactory _jsonFactory;

}