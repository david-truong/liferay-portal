/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.change.tracking.web.internal.util;

import com.liferay.change.tracking.review.CTReviewRules;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.kernel.util.GetterUtil;
import com.liferay.portal.kernel.util.HashMapBuilder;
import com.liferay.portal.kernel.util.ParamUtil;
import com.liferay.portal.kernel.util.Validator;

import jakarta.portlet.PortletRequest;

import java.util.Map;

/**
 * @author David Truong
 */
public class CTReviewRulesUtil {

	public static CTReviewRules getCTReviewRules(
		PortletRequest portletRequest) {

		Integer requiredApprovalsCount = null;

		String requiredApprovalsCountString = ParamUtil.getString(
			portletRequest, "reviewRulesRequiredApprovalsCount");

		if (Validator.isNotNull(requiredApprovalsCountString)) {
			requiredApprovalsCount = Math.max(
				0, GetterUtil.getInteger(requiredApprovalsCountString));
		}

		return new CTReviewRules(
			_getBoolean(portletRequest, "reviewRulesAuthorApprovalAllowed"),
			_getBoolean(portletRequest, "reviewRulesAuthorPublishAllowed"),
			requiredApprovalsCount);
	}

	public static Map<String, Object> getReactData(
		CTReviewRules ctReviewRules, CTReviewRules inheritedCTReviewRules) {

		return HashMapBuilder.<String, Object>put(
			"inherited",
			HashMapBuilder.<String, Object>put(
				"authorApprovalAllowed",
				inheritedCTReviewRules.isAuthorApprovalAllowed()
			).put(
				"authorPublishAllowed",
				inheritedCTReviewRules.isAuthorPublishAllowed()
			).put(
				"requiredApprovalsCount",
				GetterUtil.getInteger(
					inheritedCTReviewRules.getRequiredApprovalsCount())
			).build()
		).put(
			"values",
			HashMapBuilder.<String, Object>put(
				"authorApprovalAllowed",
				_toString(ctReviewRules.getAuthorApprovalAllowed())
			).put(
				"authorPublishAllowed",
				_toString(ctReviewRules.getAuthorPublishAllowed())
			).put(
				"requiredApprovalsCount",
				_toString(ctReviewRules.getRequiredApprovalsCount())
			).build()
		).build();
	}

	private static Boolean _getBoolean(
		PortletRequest portletRequest, String name) {

		String value = ParamUtil.getString(portletRequest, name);

		if (Validator.isNull(value)) {
			return null;
		}

		return GetterUtil.getBoolean(value);
	}

	private static String _toString(Object object) {
		if (object == null) {
			return StringPool.BLANK;
		}

		return String.valueOf(object);
	}

}