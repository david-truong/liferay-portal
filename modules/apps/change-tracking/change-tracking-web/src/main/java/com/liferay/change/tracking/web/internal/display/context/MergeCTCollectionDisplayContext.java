/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2025-06
 */

package com.liferay.change.tracking.web.internal.display.context;

import com.liferay.change.tracking.model.CTCollection;
import com.liferay.change.tracking.service.CTCollectionLocalService;
import com.liferay.change.tracking.web.internal.security.permission.resource.CTCollectionPermission;
import com.liferay.frontend.taglib.clay.servlet.taglib.util.SelectOption;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.kernel.dao.orm.QueryUtil;
import com.liferay.portal.kernel.exception.PortalException;
import com.liferay.portal.kernel.language.LanguageUtil;
import com.liferay.portal.kernel.portlet.url.builder.PortletURLBuilder;
import com.liferay.portal.kernel.security.permission.ActionKeys;
import com.liferay.portal.kernel.theme.ThemeDisplay;
import com.liferay.portal.kernel.util.HtmlUtil;
import com.liferay.portal.kernel.util.ParamUtil;
import com.liferay.portal.kernel.util.Validator;
import com.liferay.portal.kernel.util.WebKeys;
import com.liferay.portal.kernel.workflow.WorkflowConstants;

import jakarta.portlet.RenderRequest;
import jakarta.portlet.RenderResponse;

import java.util.ArrayList;
import java.util.List;

/**
 * @author David Truong
 */
public class MergeCTCollectionDisplayContext {

	public MergeCTCollectionDisplayContext(
		CTCollection ctCollection,
		CTCollectionLocalService ctCollectionLocalService,
		RenderRequest renderRequest, RenderResponse renderResponse) {

		_ctCollection = ctCollection;
		_ctCollectionLocalService = ctCollectionLocalService;
		_renderRequest = renderRequest;
		_renderResponse = renderResponse;

		_themeDisplay = (ThemeDisplay)renderRequest.getAttribute(
			WebKeys.THEME_DISPLAY);
	}

	public CTCollection getCTCollection() {
		return _ctCollection;
	}

	public String getMergeURL() {
		return PortletURLBuilder.createActionURL(
			_renderResponse
		).setActionName(
			"/change_tracking/merge_ct_collection"
		).setRedirect(
			getRedirect()
		).setParameter(
			"fromCTCollectionId", _ctCollection.getCtCollectionId()
		).buildString();
	}

	public String getRedirect() {
		String redirect = ParamUtil.getString(_renderRequest, "redirect");

		if (Validator.isNotNull(redirect)) {
			return redirect;
		}

		return PortletURLBuilder.createRenderURL(
			_renderResponse
		).setMVCRenderCommandName(
			"/change_tracking/view_changes"
		).setParameter(
			"ctCollectionId", _ctCollection.getCtCollectionId()
		).buildString();
	}

	public List<SelectOption> getSelectOptions() throws PortalException {
		List<SelectOption> selectOptions = new ArrayList<>();

		selectOptions.add(
			new SelectOption(
				LanguageUtil.get(_themeDisplay.getLocale(), "none"),
				StringPool.BLANK));

		for (CTCollection ctCollection :
				_ctCollectionLocalService.getCTCollections(
					_themeDisplay.getCompanyId(),
					new int[] {
						WorkflowConstants.STATUS_DRAFT,
						WorkflowConstants.STATUS_INCOMPLETE
					},
					QueryUtil.ALL_POS, QueryUtil.ALL_POS, null)) {

			if ((ctCollection.getCtCollectionId() ==
					_ctCollection.getCtCollectionId()) ||
				!CTCollectionPermission.contains(
					_themeDisplay.getPermissionChecker(), ctCollection,
					ActionKeys.UPDATE)) {

				continue;
			}

			selectOptions.add(
				new SelectOption(
					HtmlUtil.escape(ctCollection.getName()),
					String.valueOf(ctCollection.getCtCollectionId())));
		}

		return selectOptions;
	}

	public boolean hasDeletePermission() throws PortalException {
		return CTCollectionPermission.contains(
			_themeDisplay.getPermissionChecker(), _ctCollection,
			ActionKeys.DELETE);
	}

	private final CTCollection _ctCollection;
	private final CTCollectionLocalService _ctCollectionLocalService;
	private final RenderRequest _renderRequest;
	private final RenderResponse _renderResponse;
	private final ThemeDisplay _themeDisplay;

}