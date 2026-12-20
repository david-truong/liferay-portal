/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2025-06
 */

package com.liferay.change.tracking.web.internal.portlet.action;

import com.liferay.change.tracking.constants.CTPortletKeys;
import com.liferay.change.tracking.helper.CTCollectionSplitHelper;
import com.liferay.change.tracking.model.CTCollection;
import com.liferay.change.tracking.service.CTCollectionLocalService;
import com.liferay.change.tracking.spi.display.CTDisplayRendererRegistry;
import com.liferay.change.tracking.web.internal.constants.CTWebKeys;
import com.liferay.change.tracking.web.internal.display.context.SplitCTCollectionDisplayContext;
import com.liferay.change.tracking.web.internal.security.permission.resource.CTCollectionPermission;
import com.liferay.portal.kernel.exception.PortalException;
import com.liferay.portal.kernel.feature.flag.FeatureFlagManagerUtil;
import com.liferay.portal.kernel.language.Language;
import com.liferay.portal.kernel.portlet.bridges.mvc.MVCRenderCommand;
import com.liferay.portal.kernel.security.permission.ActionKeys;
import com.liferay.portal.kernel.service.GroupLocalService;
import com.liferay.portal.kernel.service.UserLocalService;
import com.liferay.portal.kernel.theme.ThemeDisplay;
import com.liferay.portal.kernel.util.ParamUtil;
import com.liferay.portal.kernel.util.Portal;
import com.liferay.portal.kernel.util.WebKeys;

import jakarta.portlet.PortletException;
import jakarta.portlet.RenderRequest;
import jakarta.portlet.RenderResponse;

import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

/**
 * @author David Truong
 */
@Component(
	property = {
		"jakarta.portlet.name=" + CTPortletKeys.PUBLICATIONS,
		"mvc.command.name=/change_tracking/view_split_ct_collection",
		"mvc.command.name=/change_tracking/view_split_ct_collection_status"
	},
	service = MVCRenderCommand.class
)
public class ViewSplitCTCollectionMVCRenderCommand implements MVCRenderCommand {

	@Override
	public String render(
			RenderRequest renderRequest, RenderResponse renderResponse)
		throws PortletException {

		if (!FeatureFlagManagerUtil.isEnabled("LPD-20183")) {
			throw new PortletException(
				"Splitting publications requires feature flag LPD-20183");
		}

		boolean status = false;

		if (ParamUtil.getLong(renderRequest, "backgroundTaskId") > 0) {
			status = true;
		}

		ThemeDisplay themeDisplay = (ThemeDisplay)renderRequest.getAttribute(
			WebKeys.THEME_DISPLAY);

		try {
			CTCollection ctCollection =
				_ctCollectionLocalService.getCTCollection(
					ParamUtil.getLong(renderRequest, "ctCollectionId"));

			String actionId = ActionKeys.UPDATE;

			if (status) {
				actionId = ActionKeys.VIEW;
			}

			CTCollectionPermission.check(
				themeDisplay.getPermissionChecker(), ctCollection, actionId);

			renderRequest.setAttribute(
				CTWebKeys.SPLIT_CT_COLLECTION_DISPLAY_CONTEXT,
				new SplitCTCollectionDisplayContext(
					ctCollection, _ctCollectionLocalService,
					_ctCollectionSplitHelper, _ctDisplayRendererRegistry,
					_groupLocalService,
					_portal.getHttpServletRequest(renderRequest), _language,
					renderRequest, renderResponse, _userLocalService));
		}
		catch (PortalException portalException) {
			throw new PortletException(portalException);
		}

		if (status) {
			return "/publications/view_split_ct_collection_status.jsp";
		}

		return "/publications/split_ct_collection.jsp";
	}

	@Reference
	private CTCollectionLocalService _ctCollectionLocalService;

	@Reference
	private CTCollectionSplitHelper _ctCollectionSplitHelper;

	@Reference
	private CTDisplayRendererRegistry _ctDisplayRendererRegistry;

	@Reference
	private GroupLocalService _groupLocalService;

	@Reference
	private Language _language;

	@Reference
	private Portal _portal;

	@Reference
	private UserLocalService _userLocalService;

}