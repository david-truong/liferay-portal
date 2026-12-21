/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.change.tracking.web.internal.util;

import com.liferay.change.tracking.publish.PublishBlocker;
import com.liferay.portal.kernel.json.JSONArray;
import com.liferay.portal.kernel.json.JSONFactoryUtil;
import com.liferay.portal.kernel.json.JSONUtil;

import java.util.List;
import java.util.Locale;

/**
 * @author David Truong
 */
public class PublishBlockerUtil {

	public static JSONArray toJSONArray(
		Locale locale, List<PublishBlocker> publishBlockers) {

		JSONArray jsonArray = JSONFactoryUtil.createJSONArray();

		for (PublishBlocker publishBlocker : publishBlockers) {
			jsonArray.put(
				JSONUtil.put(
					"message", publishBlocker.getLocalizedMessage(locale)
				).put(
					"remediation",
					publishBlocker.getLocalizedRemediation(locale)
				).put(
					"type", publishBlocker.getType()
				));
		}

		return jsonArray;
	}

}