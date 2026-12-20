/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2025-06
 */

package com.liferay.change.tracking.web.internal.portlet.action;

import com.liferay.change.tracking.constants.CTPortletKeys;
import com.liferay.change.tracking.model.CTCollection;
import com.liferay.change.tracking.service.CTCollectionLocalService;
import com.liferay.change.tracking.web.internal.constants.CTWebKeys;
import com.liferay.change.tracking.web.internal.display.context.MergeCTCollectionDisplayContext;
import com.liferay.change.tracking.web.internal.security.permission.resource.CTCollectionPermission;
import com.liferay.portal.kernel.exception.PortalException;
import com.liferay.portal.kernel.feature.flag.FeatureFlagManagerUtil;
import com.liferay.portal.kernel.portlet.bridges.mvc.MVCRenderCommand;
import com.liferay.portal.kernel.security.permission.ActionKeys;
import com.liferay.portal.kernel.theme.ThemeDisplay;
import com.liferay.portal.kernel.util.ParamUtil;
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
		"mvc.command.name=/change_tracking/view_merge_ct_collection"
	},
	service = MVCRenderCommand.class
)
public class ViewMergeCTCollectionMVCRenderCommand implements MVCRenderCommand {

	@Override
	public String render(
			RenderRequest renderRequest, RenderResponse renderResponse)
		throws PortletException {

		if (!FeatureFlagManagerUtil.isEnabled("LPD-20183")) {
			throw new PortletException(
				"Merging publications requires feature flag LPD-20183");
		}

		ThemeDisplay themeDisplay = (ThemeDisplay)renderRequest.getAttribute(
			WebKeys.THEME_DISPLAY);

		try {
			CTCollection ctCollection =
				_ctCollectionLocalService.getCTCollection(
					ParamUtil.getLong(renderRequest, "ctCollectionId"));

			CTCollectionPermission.check(
				themeDisplay.getPermissionChecker(), ctCollection,
				ActionKeys.UPDATE);

			renderRequest.setAttribute(
				CTWebKeys.MERGE_CT_COLLECTION_DISPLAY_CONTEXT,
				new MergeCTCollectionDisplayContext(
					ctCollection, _ctCollectionLocalService, renderRequest,
					renderResponse));
		}
		catch (PortalException portalException) {
			throw new PortletException(portalException);
		}

		return "/publications/merge_ct_collection.jsp";
	}

	@Reference
	private CTCollectionLocalService _ctCollectionLocalService;

}