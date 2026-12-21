/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.change.tracking.web.internal.display.context;

import com.liferay.change.tracking.model.CTCollection;
import com.liferay.change.tracking.review.CTReview;
import com.liferay.change.tracking.review.CTReviewConstants;
import com.liferay.change.tracking.review.CTReviewManager;
import com.liferay.change.tracking.review.CTReviewRules;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.kernel.exception.PortalException;
import com.liferay.portal.kernel.json.JSONArray;
import com.liferay.portal.kernel.json.JSONFactoryUtil;
import com.liferay.portal.kernel.json.JSONObject;
import com.liferay.portal.kernel.json.JSONUtil;
import com.liferay.portal.kernel.language.Language;
import com.liferay.portal.kernel.model.User;
import com.liferay.portal.kernel.portlet.url.builder.ResourceURLBuilder;
import com.liferay.portal.kernel.service.UserLocalService;
import com.liferay.portal.kernel.theme.ThemeDisplay;
import com.liferay.portal.kernel.util.FastDateFormatFactoryUtil;
import com.liferay.portal.kernel.util.GetterUtil;
import com.liferay.portal.kernel.util.HashMapBuilder;
import com.liferay.portal.kernel.util.WebKeys;

import jakarta.portlet.RenderResponse;

import jakarta.servlet.http.HttpServletRequest;

import java.text.Format;

import java.util.Date;
import java.util.Map;

/**
 * @author David Truong
 */
public class PublicationReviewDisplayContext {

	public PublicationReviewDisplayContext(
		CTCollection ctCollection, CTReviewManager ctReviewManager,
		HttpServletRequest httpServletRequest, Language language,
		UserLocalService userLocalService) {

		_ctCollection = ctCollection;
		_ctReviewManager = ctReviewManager;
		_language = language;
		_userLocalService = userLocalService;

		_themeDisplay = (ThemeDisplay)httpServletRequest.getAttribute(
			WebKeys.THEME_DISPLAY);
	}

	public Map<String, Object> getReactData(RenderResponse renderResponse)
		throws PortalException {

		CTReviewRules ctReviewRules =
			_ctReviewManager.getEffectiveCTReviewRules(
				_ctCollection.getCtCollectionId());

		return HashMapBuilder.<String, Object>put(
			"author",
			_ctReviewManager.isAuthor(
				_ctCollection.getCtCollectionId(), _themeDisplay.getUserId())
		).put(
			"authorApprovalAllowed", ctReviewRules.isAuthorApprovalAllowed()
		).put(
			"canReview",
			_ctCollection.isInProgress() &&
			_ctReviewManager.isReviewer(
				_ctCollection.getCtCollectionId(),
				_themeDisplay.getPermissionChecker())
		).put(
			"namespace", renderResponse.getNamespace()
		).put(
			"requiredApprovalsCount",
			GetterUtil.getInteger(ctReviewRules.getRequiredApprovalsCount())
		).put(
			"reviewState", getReviewStateJSONObject()
		).put(
			"reviewURL",
			() -> ResourceURLBuilder.createResourceURL(
				renderResponse
			).setParameter(
				"ctCollectionId", _ctCollection.getCtCollectionId()
			).setResourceID(
				"/change_tracking/review_ct_collection"
			).buildString()
		).build();
	}

	public JSONObject getReviewStateJSONObject() throws PortalException {
		JSONArray reviewsJSONArray = JSONFactoryUtil.createJSONArray();

		Format format = FastDateFormatFactoryUtil.getDateTime(
			_themeDisplay.getLocale(), _themeDisplay.getTimeZone());

		for (CTReview ctReview :
				_ctReviewManager.getCTReviews(
					_ctCollection.getCtCollectionId())) {

			Date createDate = ctReview.getCreateDate();

			reviewsJSONArray.put(
				JSONUtil.put(
					"comment", ctReview.getComment()
				).put(
					"createDate", format.format(createDate)
				).put(
					"outdated", ctReview.isOutdated()
				).put(
					"timeDescription",
					_language.format(
						_themeDisplay.getLocale(), "x-ago",
						new String[] {
							_language.getTimeDescription(
								_themeDisplay.getLocale(),
								System.currentTimeMillis() -
									createDate.getTime(),
								true)
						},
						false)
				).put(
					"type", CTReviewConstants.getTypeLabel(ctReview.getType())
				).put(
					"userName",
					() -> {
						User user = _userLocalService.fetchUser(
							ctReview.getUserId());

						if (user == null) {
							return StringPool.BLANK;
						}

						return user.getFullName();
					}
				));
		}

		return JSONUtil.put(
			"approvalsCount",
			_ctReviewManager.getApprovalsCount(
				_ctCollection.getCtCollectionId())
		).put(
			"changesRequested",
			_ctReviewManager.hasChangesRequested(
				_ctCollection.getCtCollectionId())
		).put(
			"reviews", reviewsJSONArray
		);
	}

	private final CTCollection _ctCollection;
	private final CTReviewManager _ctReviewManager;
	private final Language _language;
	private final ThemeDisplay _themeDisplay;
	private final UserLocalService _userLocalService;

}