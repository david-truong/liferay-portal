/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.change.tracking.review;

import com.liferay.portal.kernel.json.JSONFactoryUtil;
import com.liferay.portal.kernel.json.JSONObject;
import com.liferay.portal.kernel.util.GetterUtil;

/**
 * @author David Truong
 */
public class CTReviewRules {

	public static CTReviewRules fromJSONObject(JSONObject jsonObject) {
		if (jsonObject == null) {
			return new CTReviewRules(null, null, null);
		}

		Boolean authorApprovalAllowed = null;

		if (jsonObject.has("authorApprovalAllowed")) {
			authorApprovalAllowed = GetterUtil.getBoolean(
				jsonObject.get("authorApprovalAllowed"));
		}

		Boolean authorPublishAllowed = null;

		if (jsonObject.has("authorPublishAllowed")) {
			authorPublishAllowed = GetterUtil.getBoolean(
				jsonObject.get("authorPublishAllowed"));
		}

		Integer requiredApprovalsCount = null;

		if (jsonObject.has("requiredApprovalsCount")) {
			requiredApprovalsCount = Math.max(
				0,
				GetterUtil.getInteger(
					jsonObject.get("requiredApprovalsCount")));
		}

		return new CTReviewRules(
			authorApprovalAllowed, authorPublishAllowed,
			requiredApprovalsCount);
	}

	public CTReviewRules(
		Boolean authorApprovalAllowed, Boolean authorPublishAllowed,
		Integer requiredApprovalsCount) {

		_authorApprovalAllowed = authorApprovalAllowed;
		_authorPublishAllowed = authorPublishAllowed;
		_requiredApprovalsCount = requiredApprovalsCount;
	}

	public Boolean getAuthorApprovalAllowed() {
		return _authorApprovalAllowed;
	}

	public Boolean getAuthorPublishAllowed() {
		return _authorPublishAllowed;
	}

	public Integer getRequiredApprovalsCount() {
		return _requiredApprovalsCount;
	}

	public boolean isAuthorApprovalAllowed() {
		return GetterUtil.getBoolean(_authorApprovalAllowed, true);
	}

	public boolean isAuthorPublishAllowed() {
		return GetterUtil.getBoolean(_authorPublishAllowed, true);
	}

	public boolean isEmpty() {
		if ((_authorApprovalAllowed == null) &&
			(_authorPublishAllowed == null) &&
			(_requiredApprovalsCount == null)) {

			return true;
		}

		return false;
	}

	public boolean isLooserThan(CTReviewRules ctReviewRules) {
		if ((isAuthorApprovalAllowed() &&
			 !ctReviewRules.isAuthorApprovalAllowed()) ||
			(isAuthorPublishAllowed() &&
			 !ctReviewRules.isAuthorPublishAllowed()) ||
			(GetterUtil.getInteger(_requiredApprovalsCount) <
				GetterUtil.getInteger(
					ctReviewRules.getRequiredApprovalsCount()))) {

			return true;
		}

		return false;
	}

	public CTReviewRules merge(CTReviewRules ctReviewRules) {
		Boolean authorApprovalAllowed = _authorApprovalAllowed;

		if (authorApprovalAllowed == null) {
			authorApprovalAllowed = ctReviewRules.getAuthorApprovalAllowed();
		}

		Boolean authorPublishAllowed = _authorPublishAllowed;

		if (authorPublishAllowed == null) {
			authorPublishAllowed = ctReviewRules.getAuthorPublishAllowed();
		}

		Integer requiredApprovalsCount = _requiredApprovalsCount;

		if (requiredApprovalsCount == null) {
			requiredApprovalsCount = ctReviewRules.getRequiredApprovalsCount();
		}

		return new CTReviewRules(
			authorApprovalAllowed, authorPublishAllowed,
			requiredApprovalsCount);
	}

	public JSONObject toJSONObject() {
		JSONObject jsonObject = JSONFactoryUtil.createJSONObject();

		if (_authorApprovalAllowed != null) {
			jsonObject.put("authorApprovalAllowed", _authorApprovalAllowed);
		}

		if (_authorPublishAllowed != null) {
			jsonObject.put("authorPublishAllowed", _authorPublishAllowed);
		}

		if (_requiredApprovalsCount != null) {
			jsonObject.put("requiredApprovalsCount", _requiredApprovalsCount);
		}

		return jsonObject;
	}

	private final Boolean _authorApprovalAllowed;
	private final Boolean _authorPublishAllowed;
	private final Integer _requiredApprovalsCount;

}