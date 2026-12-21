/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.change.tracking.web.internal.portlet.action;

import com.liferay.change.tracking.constants.CTActionKeys;
import com.liferay.change.tracking.constants.CTConstants;
import com.liferay.change.tracking.constants.CTPortletKeys;
import com.liferay.change.tracking.model.CTEntry;
import com.liferay.change.tracking.publish.preview.CTPublishPreview;
import com.liferay.change.tracking.publish.preview.CTPublishPreviewChangeCount;
import com.liferay.change.tracking.publish.preview.CTPublishPreviewConflict;
import com.liferay.change.tracking.publish.preview.CTPublishPreviewHelper;
import com.liferay.change.tracking.service.CTEntryLocalService;
import com.liferay.change.tracking.spi.display.CTDisplayRendererRegistry;
import com.liferay.change.tracking.web.internal.display.context.DisplayContextUtil;
import com.liferay.change.tracking.web.internal.security.permission.resource.CTCollectionPermission;
import com.liferay.petra.lang.SafeCloseable;
import com.liferay.portal.kernel.change.tracking.CTCollectionThreadLocal;
import com.liferay.portal.kernel.change.tracking.sql.CTSQLModeThreadLocal;
import com.liferay.portal.kernel.json.JSONArray;
import com.liferay.portal.kernel.json.JSONObject;
import com.liferay.portal.kernel.json.JSONUtil;
import com.liferay.portal.kernel.language.Language;
import com.liferay.portal.kernel.model.BaseModel;
import com.liferay.portal.kernel.model.Group;
import com.liferay.portal.kernel.model.Layout;
import com.liferay.portal.kernel.portlet.JSONPortletResponseUtil;
import com.liferay.portal.kernel.portlet.bridges.mvc.BaseMVCResourceCommand;
import com.liferay.portal.kernel.portlet.bridges.mvc.MVCResourceCommand;
import com.liferay.portal.kernel.service.GroupLocalService;
import com.liferay.portal.kernel.service.LayoutLocalService;
import com.liferay.portal.kernel.theme.ThemeDisplay;
import com.liferay.portal.kernel.util.LocaleUtil;
import com.liferay.portal.kernel.util.ParamUtil;
import com.liferay.portal.kernel.util.WebKeys;

import jakarta.portlet.ResourceRequest;
import jakarta.portlet.ResourceResponse;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

/**
 * @author David Truong
 */
@Component(
	property = {
		"jakarta.portlet.name=" + CTPortletKeys.PUBLICATIONS,
		"mvc.command.name=/change_tracking/get_publish_preview"
	},
	service = MVCResourceCommand.class
)
public class GetPublishPreviewMVCResourceCommand
	extends BaseMVCResourceCommand {

	@Override
	protected void doServeResource(
			ResourceRequest resourceRequest, ResourceResponse resourceResponse)
		throws Exception {

		ThemeDisplay themeDisplay = (ThemeDisplay)resourceRequest.getAttribute(
			WebKeys.THEME_DISPLAY);

		long ctCollectionId = ParamUtil.getLong(
			resourceRequest, "ctCollectionId");

		CTCollectionPermission.check(
			themeDisplay.getPermissionChecker(), ctCollectionId,
			CTActionKeys.PUBLISH);

		CTPublishPreview ctPublishPreview =
			_ctPublishPreviewHelper.getCTPublishPreview(
				ctCollectionId, themeDisplay.getLocale());

		Map<Long, String> siteNames = new LinkedHashMap<>(
			DisplayContextUtil.getSiteNames(
				ctCollectionId, true, themeDisplay));

		siteNames.put(0L, _language.get(themeDisplay.getLocale(), "system"));

		Set<Long> modelClassNameIds = new HashSet<>();

		for (CTPublishPreviewChangeCount ctPublishPreviewChangeCount :
				ctPublishPreview.getCTPublishPreviewChangeCounts()) {

			modelClassNameIds.add(
				ctPublishPreviewChangeCount.getModelClassNameId());
		}

		for (CTPublishPreviewConflict ctPublishPreviewConflict :
				ctPublishPreview.getCTPublishPreviewConflicts()) {

			modelClassNameIds.add(
				ctPublishPreviewConflict.getModelClassNameId());
		}

		JSONObject typeNamesJSONObject =
			DisplayContextUtil.getTypeNamesJSONObject(
				modelClassNameIds, _ctDisplayRendererRegistry, themeDisplay);

		JSONPortletResponseUtil.writeJSON(
			resourceRequest, resourceResponse,
			JSONUtil.put(
				"changeCounts",
				JSONUtil.toJSONArray(
					ctPublishPreview.getCTPublishPreviewChangeCounts(),
					ctPublishPreviewChangeCount -> JSONUtil.put(
						"additionCount",
						ctPublishPreviewChangeCount.getAdditionCount()
					).put(
						"deletionCount",
						ctPublishPreviewChangeCount.getDeletionCount()
					).put(
						"href",
						DisplayContextUtil.getViewChangesURL(
							ctCollectionId,
							_getViewChangesGroupId(
								ctPublishPreviewChangeCount.getGroupId()),
							resourceResponse,
							ctPublishPreviewChangeCount.getModelClassNameId(),
							true)
					).put(
						"modificationCount",
						ctPublishPreviewChangeCount.getModificationCount()
					).put(
						"siteName",
						_getSiteName(
							ctPublishPreviewChangeCount.getGroupId(),
							themeDisplay.getLocale(), siteNames)
					).put(
						"typeName",
						typeNamesJSONObject.getString(
							String.valueOf(
								ctPublishPreviewChangeCount.
									getModelClassNameId()))
					))
			).put(
				"conflicts",
				JSONUtil.toJSONArray(
					ctPublishPreview.getCTPublishPreviewConflicts(),
					ctPublishPreviewConflict -> JSONUtil.put(
						"conflictDescription",
						ctPublishPreviewConflict.getConflictDescription()
					).put(
						"resolutionDescription",
						ctPublishPreviewConflict.getResolutionDescription()
					).put(
						"resolved", ctPublishPreviewConflict.isResolved()
					).put(
						"title",
						_getTitle(
							ctCollectionId, ctPublishPreviewConflict,
							themeDisplay.getLocale())
					).put(
						"typeName",
						typeNamesJSONObject.getString(
							String.valueOf(
								ctPublishPreviewConflict.getModelClassNameId()))
					))
			).put(
				"friendlyURLChanges",
				JSONUtil.toJSONArray(
					ctPublishPreview.getCTPublishPreviewFriendlyURLChanges(),
					ctPublishPreviewFriendlyURLChange -> {
						Locale locale = LocaleUtil.fromLanguageId(
							ctPublishPreviewFriendlyURLChange.getLanguageId());

						return JSONUtil.put(
							"automaticallyResolved",
							ctPublishPreviewFriendlyURLChange.
								isAutomaticallyResolved()
						).put(
							"language",
							locale.getDisplayName(themeDisplay.getLocale())
						).put(
							"pageName",
							() -> {
								Layout layout = _getLayout(
									ctCollectionId,
									ctPublishPreviewFriendlyURLChange.
										getPlid());

								if (layout == null) {
									return null;
								}

								return layout.getName(themeDisplay.getLocale());
							}
						).put(
							"productionFriendlyURL",
							ctPublishPreviewFriendlyURLChange.
								getProductionFriendlyURL()
						).put(
							"publicationFriendlyURL",
							ctPublishPreviewFriendlyURLChange.
								getPublicationFriendlyURL()
						).put(
							"siteName",
							_getSiteName(
								ctPublishPreviewFriendlyURLChange.getGroupId(),
								themeDisplay.getLocale(), siteNames)
						);
					})
			).put(
				"latestCTSchemaVersion",
				ctPublishPreview.isLatestCTSchemaVersion()
			).put(
				"pages",
				_getPagesJSONArray(
					ctCollectionId, themeDisplay.getLocale(),
					ctPublishPreview.getPlids(), siteNames)
			));
	}

	private Layout _getLayout(long ctCollectionId, long plid) {
		Layout layout = null;

		try (SafeCloseable safeCloseable =
				CTCollectionThreadLocal.setCTCollectionIdWithSafeCloseable(
					ctCollectionId)) {

			layout = _layoutLocalService.fetchLayout(plid);
		}

		if (layout == null) {
			try (SafeCloseable safeCloseable =
					CTCollectionThreadLocal.
						setProductionModeWithSafeCloseable()) {

				layout = _layoutLocalService.fetchLayout(plid);
			}
		}

		if ((layout != null) && layout.isDraftLayout()) {
			return _getLayout(ctCollectionId, layout.getClassPK());
		}

		return layout;
	}

	private JSONArray _getPagesJSONArray(
			long ctCollectionId, Locale locale, Set<Long> plids,
			Map<Long, String> siteNames)
		throws Exception {

		Set<Long> layoutPlids = new HashSet<>();

		return JSONUtil.toJSONArray(
			plids,
			plid -> {
				Layout layout = _getLayout(ctCollectionId, plid);

				if ((layout == null) || !layoutPlids.add(layout.getPlid())) {
					return null;
				}

				return JSONUtil.put(
					"name", layout.getName(locale)
				).put(
					"siteName",
					_getSiteName(layout.getGroupId(), locale, siteNames)
				);
			});
	}

	private String _getSiteName(
			long groupId, Locale locale, Map<Long, String> siteNames)
		throws Exception {

		String siteName = siteNames.get(groupId);

		if (siteName != null) {
			return siteName;
		}

		Group group = _groupLocalService.fetchGroup(groupId);

		if (group == null) {
			return siteNames.get(0L);
		}

		siteName = group.getDescriptiveName(locale);

		siteNames.put(groupId, siteName);

		return siteName;
	}

	private <T extends BaseModel<T>> String _getTitle(
		long ctCollectionId, CTPublishPreviewConflict ctPublishPreviewConflict,
		Locale locale) {

		CTEntry ctEntry = _ctEntryLocalService.fetchCTEntry(
			ctCollectionId, ctPublishPreviewConflict.getModelClassNameId(),
			ctPublishPreviewConflict.getSourcePrimaryKey());

		if (ctEntry != null) {
			return _ctDisplayRendererRegistry.getTitle(
				ctCollectionId, ctEntry, locale);
		}

		T model = _ctDisplayRendererRegistry.fetchCTModel(
			ctPublishPreviewConflict.getModelClassNameId(),
			ctPublishPreviewConflict.getTargetPrimaryKey());

		if (model == null) {
			return _ctDisplayRendererRegistry.getTypeName(
				locale, ctPublishPreviewConflict.getModelClassNameId());
		}

		return _ctDisplayRendererRegistry.getTitle(
			CTConstants.CT_COLLECTION_ID_PRODUCTION,
			CTSQLModeThreadLocal.CTSQLMode.DEFAULT, locale, model,
			ctPublishPreviewConflict.getModelClassNameId());
	}

	private long _getViewChangesGroupId(long groupId) {
		if (groupId == 0) {
			return -1;
		}

		return groupId;
	}

	@Reference
	private CTDisplayRendererRegistry _ctDisplayRendererRegistry;

	@Reference
	private CTEntryLocalService _ctEntryLocalService;

	@Reference
	private CTPublishPreviewHelper _ctPublishPreviewHelper;

	@Reference
	private GroupLocalService _groupLocalService;

	@Reference
	private Language _language;

	@Reference
	private LayoutLocalService _layoutLocalService;

}
