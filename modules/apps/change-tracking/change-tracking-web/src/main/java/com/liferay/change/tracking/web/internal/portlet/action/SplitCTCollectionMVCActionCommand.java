/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2025-06
 */

package com.liferay.change.tracking.web.internal.portlet.action;

import com.liferay.change.tracking.constants.CTActionKeys;
import com.liferay.change.tracking.constants.CTPortletKeys;
import com.liferay.change.tracking.exception.CTLocalizedException;
import com.liferay.change.tracking.helper.CTCollectionSplitHelper;
import com.liferay.change.tracking.model.CTCollection;
import com.liferay.change.tracking.service.CTCollectionLocalService;
import com.liferay.change.tracking.web.internal.security.permission.resource.CTCollectionPermission;
import com.liferay.change.tracking.web.internal.security.permission.resource.CTPermission;
import com.liferay.petra.string.StringBundler;
import com.liferay.portal.kernel.exception.PortalException;
import com.liferay.portal.kernel.feature.flag.FeatureFlagManagerUtil;
import com.liferay.portal.kernel.json.JSONArray;
import com.liferay.portal.kernel.json.JSONFactory;
import com.liferay.portal.kernel.json.JSONObject;
import com.liferay.portal.kernel.json.JSONUtil;
import com.liferay.portal.kernel.language.Language;
import com.liferay.portal.kernel.log.Log;
import com.liferay.portal.kernel.log.LogFactoryUtil;
import com.liferay.portal.kernel.model.ModelHintsUtil;
import com.liferay.portal.kernel.portlet.JSONPortletResponseUtil;
import com.liferay.portal.kernel.portlet.bridges.mvc.BaseMVCActionCommand;
import com.liferay.portal.kernel.portlet.bridges.mvc.MVCActionCommand;
import com.liferay.portal.kernel.portlet.url.builder.PortletURLBuilder;
import com.liferay.portal.kernel.security.auth.PrincipalException;
import com.liferay.portal.kernel.security.permission.ActionKeys;
import com.liferay.portal.kernel.security.permission.PermissionChecker;
import com.liferay.portal.kernel.theme.ThemeDisplay;
import com.liferay.portal.kernel.util.ParamUtil;
import com.liferay.portal.kernel.util.Portal;
import com.liferay.portal.kernel.util.ResourceBundleUtil;
import com.liferay.portal.kernel.util.StringUtil;
import com.liferay.portal.kernel.util.Validator;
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
		"mvc.command.name=/change_tracking/split_ct_collection"
	},
	service = MVCActionCommand.class
)
public class SplitCTCollectionMVCActionCommand extends BaseMVCActionCommand {

	@Override
	protected void doProcessAction(
			ActionRequest actionRequest, ActionResponse actionResponse)
		throws Exception {

		ThemeDisplay themeDisplay = (ThemeDisplay)actionRequest.getAttribute(
			WebKeys.THEME_DISPLAY);

		try {
			CTCollection ctCollection =
				_ctCollectionLocalService.getCTCollection(
					ParamUtil.getLong(actionRequest, "ctCollectionId"));

			_checkPermissions(
				themeDisplay.getPermissionChecker(), ctCollection);

			boolean copyCollaborators = ParamUtil.getBoolean(
				actionRequest, "copyCollaborators");

			String description = _getDescription(
				ctCollection, copyCollaborators, themeDisplay);

			JSONArray groupsJSONArray = _jsonFactory.createJSONArray(
				ParamUtil.getString(actionRequest, "groups"));

			for (int i = 0; i < groupsJSONArray.length(); i++) {
				JSONObject groupJSONObject = groupsJSONArray.getJSONObject(i);

				groupJSONObject.put("description", description);
			}

			long backgroundTaskId =
				_ctCollectionSplitHelper.addSplitCTCollectionBackgroundTask(
					themeDisplay.getUserId(), ctCollection.getCtCollectionId(),
					copyCollaborators, groupsJSONArray);

			JSONPortletResponseUtil.writeJSON(
				actionRequest, actionResponse,
				JSONUtil.put(
					"redirectURL",
					PortletURLBuilder.createRenderURL(
						_portal.getLiferayPortletResponse(actionResponse)
					).setMVCRenderCommandName(
						"/change_tracking/view_split_ct_collection_status"
					).setParameter(
						"backgroundTaskId", backgroundTaskId
					).setParameter(
						"ctCollectionId", ctCollection.getCtCollectionId()
					).buildString()));
		}
		catch (CTLocalizedException ctLocalizedException) {
			if (_log.isDebugEnabled()) {
				_log.debug(ctLocalizedException);
			}

			JSONPortletResponseUtil.writeJSON(
				actionRequest, actionResponse,
				JSONUtil.put(
					"errorMessage",
					ctLocalizedException.formatMessage(
						ResourceBundleUtil.getBundle(
							themeDisplay.getLocale(),
							SplitCTCollectionMVCActionCommand.class))));
		}
		catch (PortalException portalException) {
			_log.error(portalException);

			JSONPortletResponseUtil.writeJSON(
				actionRequest, actionResponse,
				JSONUtil.put(
					"errorMessage",
					_language.get(
						themeDisplay.getLocale(),
						"an-unexpected-error-occurred")));
		}

		hideDefaultErrorMessage(actionRequest);
		hideDefaultSuccessMessage(actionRequest);
	}

	private void _checkPermissions(
			PermissionChecker permissionChecker, CTCollection ctCollection)
		throws PortalException {

		if (!FeatureFlagManagerUtil.isEnabled("LPD-20183") ||
			!CTPermission.contains(
				permissionChecker, CTActionKeys.ADD_PUBLICATION)) {

			throw new PrincipalException.MustHavePermission(
				permissionChecker, CTCollection.class.getName(),
				ctCollection.getCtCollectionId(), CTActionKeys.ADD_PUBLICATION);
		}

		CTCollectionPermission.check(
			permissionChecker, ctCollection, ActionKeys.UPDATE);
	}

	private String _getDescription(
		CTCollection ctCollection, boolean copyDescription,
		ThemeDisplay themeDisplay) {

		String description = _language.format(
			themeDisplay.getLocale(), "split-from-x", ctCollection.getName());

		if (copyDescription &&
			Validator.isNotNull(ctCollection.getDescription())) {

			description = StringBundler.concat(
				ctCollection.getDescription(), " | ", description);
		}

		return StringUtil.shorten(
			description,
			ModelHintsUtil.getMaxLength(
				CTCollection.class.getName(), "description"));
	}

	private static final Log _log = LogFactoryUtil.getLog(
		SplitCTCollectionMVCActionCommand.class);

	@Reference
	private CTCollectionLocalService _ctCollectionLocalService;

	@Reference
	private CTCollectionSplitHelper _ctCollectionSplitHelper;

	@Reference
	private JSONFactory _jsonFactory;

	@Reference
	private Language _language;

	@Reference
	private Portal _portal;

}