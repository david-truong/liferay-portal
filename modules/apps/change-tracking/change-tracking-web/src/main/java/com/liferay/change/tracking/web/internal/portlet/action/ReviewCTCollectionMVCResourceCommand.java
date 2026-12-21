/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.change.tracking.web.internal.portlet.action;

import com.liferay.change.tracking.constants.CTPortletKeys;
import com.liferay.change.tracking.exception.CTLocalizedException;
import com.liferay.change.tracking.model.CTCollection;
import com.liferay.change.tracking.review.CTReviewManager;
import com.liferay.change.tracking.service.CTCollectionLocalService;
import com.liferay.change.tracking.web.internal.display.context.PublicationReviewDisplayContext;
import com.liferay.portal.kernel.json.JSONUtil;
import com.liferay.portal.kernel.language.Language;
import com.liferay.portal.kernel.log.Log;
import com.liferay.portal.kernel.log.LogFactoryUtil;
import com.liferay.portal.kernel.portlet.JSONPortletResponseUtil;
import com.liferay.portal.kernel.portlet.bridges.mvc.BaseMVCResourceCommand;
import com.liferay.portal.kernel.portlet.bridges.mvc.MVCResourceCommand;
import com.liferay.portal.kernel.security.auth.AuthTokenUtil;
import com.liferay.portal.kernel.security.auth.PrincipalException;
import com.liferay.portal.kernel.service.UserLocalService;
import com.liferay.portal.kernel.servlet.HttpMethods;
import com.liferay.portal.kernel.theme.ThemeDisplay;
import com.liferay.portal.kernel.util.ParamUtil;
import com.liferay.portal.kernel.util.Portal;
import com.liferay.portal.kernel.util.ResourceBundleUtil;
import com.liferay.portal.kernel.util.StringUtil;
import com.liferay.portal.kernel.util.WebKeys;

import jakarta.portlet.ResourceRequest;
import jakarta.portlet.ResourceResponse;

import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

/**
 * @author David Truong
 */
@Component(
	property = {
		"jakarta.portlet.name=" + CTPortletKeys.PUBLICATIONS,
		"mvc.command.name=/change_tracking/review_ct_collection"
	},
	service = MVCResourceCommand.class
)
public class ReviewCTCollectionMVCResourceCommand
	extends BaseMVCResourceCommand {

	@Override
	protected void doServeResource(
			ResourceRequest resourceRequest, ResourceResponse resourceResponse)
		throws Exception {

		if (!StringUtil.equals(resourceRequest.getMethod(), HttpMethods.POST)) {
			return;
		}

		ThemeDisplay themeDisplay = (ThemeDisplay)resourceRequest.getAttribute(
			WebKeys.THEME_DISPLAY);

		long ctCollectionId = ParamUtil.getLong(
			resourceRequest, "ctCollectionId");

		try {
			AuthTokenUtil.checkCSRFToken(
				_portal.getHttpServletRequest(resourceRequest),
				ReviewCTCollectionMVCResourceCommand.class.getName());

			_ctReviewManager.addCTReview(
				ctCollectionId, ParamUtil.getInteger(resourceRequest, "type"),
				ParamUtil.getString(resourceRequest, "comment"));
		}
		catch (CTLocalizedException ctLocalizedException) {
			JSONPortletResponseUtil.writeJSON(
				resourceRequest, resourceResponse,
				JSONUtil.put(
					"errorMessage",
					ctLocalizedException.formatMessage(
						ResourceBundleUtil.getBundle(
							themeDisplay.getLocale(), getClass()))));

			return;
		}
		catch (PrincipalException principalException) {
			if (_log.isWarnEnabled()) {
				_log.warn(principalException);
			}

			JSONPortletResponseUtil.writeJSON(
				resourceRequest, resourceResponse,
				JSONUtil.put(
					"errorMessage",
					_language.get(
						themeDisplay.getLocale(),
						"you-do-not-have-the-required-permissions")));

			return;
		}

		CTCollection ctCollection = _ctCollectionLocalService.getCTCollection(
			ctCollectionId);

		PublicationReviewDisplayContext publicationReviewDisplayContext =
			new PublicationReviewDisplayContext(
				ctCollection, _ctReviewManager,
				_portal.getHttpServletRequest(resourceRequest), _language,
				_userLocalService);

		JSONPortletResponseUtil.writeJSON(
			resourceRequest, resourceResponse,
			publicationReviewDisplayContext.getReviewStateJSONObject());
	}

	private static final Log _log = LogFactoryUtil.getLog(
		ReviewCTCollectionMVCResourceCommand.class);

	@Reference
	private CTCollectionLocalService _ctCollectionLocalService;

	@Reference
	private CTReviewManager _ctReviewManager;

	@Reference
	private Language _language;

	@Reference
	private Portal _portal;

	@Reference
	private UserLocalService _userLocalService;

}