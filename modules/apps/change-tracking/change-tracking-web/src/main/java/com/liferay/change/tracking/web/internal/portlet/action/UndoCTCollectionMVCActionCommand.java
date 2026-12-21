/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.change.tracking.web.internal.portlet.action;

import com.liferay.change.tracking.configuration.helper.CTSettingsConfigurationHelper;
import com.liferay.change.tracking.conflict.ConflictInfo;
import com.liferay.change.tracking.constants.CTPortletKeys;
import com.liferay.change.tracking.exception.CTLocalizedException;
import com.liferay.change.tracking.model.CTCollection;
import com.liferay.change.tracking.service.CTCollectionLocalService;
import com.liferay.change.tracking.service.CTCollectionService;
import com.liferay.change.tracking.web.internal.helper.PublicationRevertHelper;
import com.liferay.petra.string.StringBundler;
import com.liferay.portal.kernel.exception.PortalException;
import com.liferay.portal.kernel.json.JSONUtil;
import com.liferay.portal.kernel.language.Language;
import com.liferay.portal.kernel.log.Log;
import com.liferay.portal.kernel.log.LogFactoryUtil;
import com.liferay.portal.kernel.portlet.JSONPortletResponseUtil;
import com.liferay.portal.kernel.portlet.PortletURLFactoryUtil;
import com.liferay.portal.kernel.portlet.bridges.mvc.BaseMVCActionCommand;
import com.liferay.portal.kernel.portlet.bridges.mvc.MVCActionCommand;
import com.liferay.portal.kernel.security.auth.PrincipalException;
import com.liferay.portal.kernel.servlet.SessionErrors;
import com.liferay.portal.kernel.theme.ThemeDisplay;
import com.liferay.portal.kernel.util.ListUtil;
import com.liferay.portal.kernel.util.ParamUtil;
import com.liferay.portal.kernel.util.Portal;
import com.liferay.portal.kernel.util.Validator;
import com.liferay.portal.kernel.util.WebKeys;

import jakarta.portlet.ActionRequest;
import jakarta.portlet.ActionResponse;
import jakarta.portlet.PortletRequest;
import jakarta.portlet.PortletURL;

import java.util.List;
import java.util.Map;

import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

/**
 * @author Samuel Trong Tran
 */
@Component(
	property = {
		"jakarta.portlet.name=" + CTPortletKeys.PUBLICATIONS,
		"mvc.command.name=/change_tracking/undo_ct_collection"
	},
	service = MVCActionCommand.class
)
public class UndoCTCollectionMVCActionCommand extends BaseMVCActionCommand {

	@Override
	protected void doProcessAction(
			ActionRequest actionRequest, ActionResponse actionResponse)
		throws Exception {

		ThemeDisplay themeDisplay = (ThemeDisplay)actionRequest.getAttribute(
			WebKeys.THEME_DISPLAY);

		long ctCollectionId = ParamUtil.getLong(
			actionRequest, "ctCollectionId");

		CTCollection ctCollection = _ctCollectionLocalService.getCTCollection(
			ctCollectionId);

		if (!ParamUtil.getBoolean(actionRequest, "confirmConflicts") &&
			ListUtil.isNotEmpty(
				_publicationRevertHelper.getLaterPublishedCTEntries(
					ctCollection))) {

			_writeErrorJSON(
				actionRequest, actionResponse,
				_language.format(
					themeDisplay.getLocale(),
					"confirm-that-reverting-x-can-overwrite-changes-from-" +
						"later-publications",
					ctCollection.getName(), false));

			return;
		}

		String name = ParamUtil.getString(actionRequest, "name");

		if (Validator.isNull(name)) {
			name = StringBundler.concat(
				_language.get(themeDisplay.getLocale(), "revert"), " \"",
				ctCollection.getName(), "\"");
		}

		CTCollection revertCTCollection = null;

		try {
			revertCTCollection = _ctCollectionService.undoCTCollection(
				ctCollectionId, themeDisplay.getUserId(), name,
				ParamUtil.getString(actionRequest, "description"));
		}
		catch (CTLocalizedException ctLocalizedException) {
			_log.error(ctLocalizedException);

			_writeErrorJSON(
				actionRequest, actionResponse,
				ctLocalizedException.formatMessage(
					_portal.getResourceBundle(themeDisplay.getLocale())));

			return;
		}
		catch (PrincipalException principalException) {
			_log.error(principalException);

			_writeErrorJSON(
				actionRequest, actionResponse,
				_language.get(
					themeDisplay.getLocale(),
					"you-do-not-have-permission-to-revert-this-publication"));

			return;
		}
		catch (Exception exception) {
			_log.error(exception);

			SessionErrors.add(
				actionRequest, Exception.class.getName(), exception);

			_writeErrorJSON(
				actionRequest, actionResponse,
				_language.get(
					themeDisplay.getLocale(), "failed-to-revert-publication"));

			return;
		}

		PortletURL redirectURL = PortletURLFactoryUtil.create(
			actionRequest, CTPortletKeys.PUBLICATIONS,
			PortletRequest.RENDER_PHASE);

		redirectURL.setParameter(
			"ctCollectionId",
			String.valueOf(revertCTCollection.getCtCollectionId()));
		redirectURL.setParameter(
			"mvcRenderCommandName",
			_publish(
				ParamUtil.getString(actionRequest, "publishTime", "now"),
				revertCTCollection, themeDisplay.getUserId()));

		JSONPortletResponseUtil.writeJSON(
			actionRequest, actionResponse,
			JSONUtil.put(
				"ctCollectionId",
				String.valueOf(revertCTCollection.getCtCollectionId())
			).put(
				"redirect", true
			).put(
				"revertedRedirectURL", redirectURL.toString()
			));

		hideDefaultSuccessMessage(actionRequest);
	}

	private boolean _isPublishable(CTCollection ctCollection)
		throws Exception {

		if (_ctCollectionLocalService.hasUnapprovedChanges(
				ctCollection.getCtCollectionId()) &&
			!_ctSettingsConfigurationHelper.isUnapprovedChangesAllowed(
				ctCollection.getCompanyId())) {

			return false;
		}

		Map<Long, List<ConflictInfo>> conflictInfosMap =
			_ctCollectionLocalService.checkConflicts(ctCollection);

		for (List<ConflictInfo> conflictInfos : conflictInfosMap.values()) {
			for (ConflictInfo conflictInfo : conflictInfos) {
				if (!conflictInfo.isResolved()) {
					return false;
				}
			}
		}

		return true;
	}

	private String _publish(
			String publishTime, CTCollection revertCTCollection, long userId)
		throws Exception {

		if (!publishTime.equals("now")) {
			return "/change_tracking/view_changes";
		}

		if (!_isPublishable(revertCTCollection)) {
			return "/change_tracking/view_conflicts";
		}

		try {
			_ctCollectionService.publishCTCollection(
				userId, revertCTCollection.getCtCollectionId());
		}
		catch (PortalException portalException) {
			_log.error(portalException);

			return "/change_tracking/view_conflicts";
		}

		return "/change_tracking/view_history";
	}

	private void _writeErrorJSON(
			ActionRequest actionRequest, ActionResponse actionResponse,
			String errorMessage)
		throws Exception {

		hideDefaultErrorMessage(actionRequest);

		JSONPortletResponseUtil.writeJSON(
			actionRequest, actionResponse,
			JSONUtil.put("errorMessage", errorMessage));
	}

	private static final Log _log = LogFactoryUtil.getLog(
		UndoCTCollectionMVCActionCommand.class);

	@Reference
	private CTCollectionLocalService _ctCollectionLocalService;

	@Reference
	private CTCollectionService _ctCollectionService;

	@Reference
	private CTSettingsConfigurationHelper _ctSettingsConfigurationHelper;

	@Reference
	private Language _language;

	@Reference
	private Portal _portal;

	@Reference
	private PublicationRevertHelper _publicationRevertHelper;

}