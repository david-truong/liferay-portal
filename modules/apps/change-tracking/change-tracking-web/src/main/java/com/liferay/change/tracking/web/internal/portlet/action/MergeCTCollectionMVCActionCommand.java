/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2025-06
 */

package com.liferay.change.tracking.web.internal.portlet.action;

import com.liferay.change.tracking.constants.CTPortletKeys;
import com.liferay.change.tracking.exception.CTCollectionStatusException;
import com.liferay.change.tracking.exception.CTLocalizedException;
import com.liferay.change.tracking.exception.CTPublishConflictException;
import com.liferay.change.tracking.helper.CTCollectionSplitHelper;
import com.liferay.change.tracking.web.internal.security.permission.resource.CTCollectionPermission;
import com.liferay.portal.kernel.feature.flag.FeatureFlagManagerUtil;
import com.liferay.portal.kernel.portlet.bridges.mvc.BaseMVCActionCommand;
import com.liferay.portal.kernel.portlet.bridges.mvc.MVCActionCommand;
import com.liferay.portal.kernel.portlet.url.builder.PortletURLBuilder;
import com.liferay.portal.kernel.security.auth.PrincipalException;
import com.liferay.portal.kernel.security.permission.ActionKeys;
import com.liferay.portal.kernel.security.permission.PermissionChecker;
import com.liferay.portal.kernel.servlet.SessionErrors;
import com.liferay.portal.kernel.theme.ThemeDisplay;
import com.liferay.portal.kernel.util.ParamUtil;
import com.liferay.portal.kernel.util.Portal;
import com.liferay.portal.kernel.util.WebKeys;

import jakarta.portlet.ActionRequest;
import jakarta.portlet.ActionResponse;

import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

/**
 * @author David Truong
 */
@Component(
	property = {
		"jakarta.portlet.name=" + CTPortletKeys.PUBLICATIONS,
		"mvc.command.name=/change_tracking/merge_ct_collection"
	},
	service = MVCActionCommand.class
)
public class MergeCTCollectionMVCActionCommand extends BaseMVCActionCommand {

	@Override
	protected void doProcessAction(
			ActionRequest actionRequest, ActionResponse actionResponse)
		throws Exception {

		ThemeDisplay themeDisplay = (ThemeDisplay)actionRequest.getAttribute(
			WebKeys.THEME_DISPLAY);

		PermissionChecker permissionChecker =
			themeDisplay.getPermissionChecker();

		long fromCTCollectionId = ParamUtil.getLong(
			actionRequest, "fromCTCollectionId");
		long toCTCollectionId = ParamUtil.getLong(
			actionRequest, "toCTCollectionId");

		if (!FeatureFlagManagerUtil.isEnabled("LPD-20183")) {
			throw new PrincipalException.MustHavePermission(
				permissionChecker, ActionKeys.UPDATE);
		}

		CTCollectionPermission.check(
			permissionChecker, fromCTCollectionId, ActionKeys.UPDATE);
		CTCollectionPermission.check(
			permissionChecker, toCTCollectionId, ActionKeys.UPDATE);

		boolean deleteFromCTCollection = false;

		if (ParamUtil.getBoolean(actionRequest, "deleteFromCTCollection") &&
			CTCollectionPermission.contains(
				permissionChecker, fromCTCollectionId, ActionKeys.DELETE)) {

			deleteFromCTCollection = true;
		}

		try {
			_ctCollectionSplitHelper.mergeCTCollection(
				fromCTCollectionId, toCTCollectionId, deleteFromCTCollection);

			sendRedirect(
				actionRequest, actionResponse,
				PortletURLBuilder.createRenderURL(
					_portal.getLiferayPortletResponse(actionResponse)
				).setMVCRenderCommandName(
					"/change_tracking/view_changes"
				).setParameter(
					"ctCollectionId", toCTCollectionId
				).buildString());
		}
		catch (CTCollectionStatusException | CTLocalizedException |
			   CTPublishConflictException exception) {

			SessionErrors.add(actionRequest, exception.getClass(), exception);

			hideDefaultErrorMessage(actionRequest);

			sendRedirect(
				actionRequest, actionResponse,
				PortletURLBuilder.createRenderURL(
					_portal.getLiferayPortletResponse(actionResponse)
				).setMVCRenderCommandName(
					"/change_tracking/view_merge_ct_collection"
				).setRedirect(
					ParamUtil.getString(actionRequest, "redirect")
				).setParameter(
					"ctCollectionId", fromCTCollectionId
				).buildString());
		}
	}

	@Reference
	private CTCollectionSplitHelper _ctCollectionSplitHelper;

	@Reference
	private Portal _portal;

}