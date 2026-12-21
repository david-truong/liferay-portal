/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2025-06
 */

package com.liferay.change.tracking.web.internal.display.context;

import com.liferay.change.tracking.conflict.ConflictInfo;
import com.liferay.change.tracking.helper.CTCollectionSplitHelper;
import com.liferay.change.tracking.model.CTCollection;
import com.liferay.change.tracking.model.CTEntry;
import com.liferay.change.tracking.service.CTCollectionLocalService;
import com.liferay.change.tracking.spi.display.CTDisplayRendererRegistry;
import com.liferay.petra.string.StringBundler;
import com.liferay.portal.kernel.exception.PortalException;
import com.liferay.portal.kernel.json.JSONArray;
import com.liferay.portal.kernel.json.JSONFactoryUtil;
import com.liferay.portal.kernel.json.JSONObject;
import com.liferay.portal.kernel.json.JSONUtil;
import com.liferay.portal.kernel.language.Language;
import com.liferay.portal.kernel.model.Group;
import com.liferay.portal.kernel.model.ModelHintsUtil;
import com.liferay.portal.kernel.model.User;
import com.liferay.portal.kernel.portlet.url.builder.PortletURLBuilder;
import com.liferay.portal.kernel.portlet.url.builder.ResourceURLBuilder;
import com.liferay.portal.kernel.search.Field;
import com.liferay.portal.kernel.service.GroupLocalService;
import com.liferay.portal.kernel.service.UserLocalService;
import com.liferay.portal.kernel.theme.ThemeDisplay;
import com.liferay.portal.kernel.util.GetterUtil;
import com.liferay.portal.kernel.util.HashMapBuilder;
import com.liferay.portal.kernel.util.ParamUtil;
import com.liferay.portal.kernel.util.Validator;
import com.liferay.portal.kernel.util.WebKeys;
import com.liferay.portal.search.document.Document;

import jakarta.portlet.RenderRequest;
import jakarta.portlet.RenderResponse;

import jakarta.servlet.http.HttpServletRequest;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * @author David Truong
 */
public class SplitCTCollectionDisplayContext {

	public SplitCTCollectionDisplayContext(
		CTCollection ctCollection,
		CTCollectionLocalService ctCollectionLocalService,
		CTCollectionSplitHelper ctCollectionSplitHelper,
		CTDisplayRendererRegistry ctDisplayRendererRegistry,
		GroupLocalService groupLocalService,
		HttpServletRequest httpServletRequest, Language language,
		RenderRequest renderRequest, RenderResponse renderResponse,
		UserLocalService userLocalService) {

		_ctCollection = ctCollection;
		_ctCollectionLocalService = ctCollectionLocalService;
		_ctCollectionSplitHelper = ctCollectionSplitHelper;
		_ctDisplayRendererRegistry = ctDisplayRendererRegistry;
		_groupLocalService = groupLocalService;
		_httpServletRequest = httpServletRequest;
		_language = language;
		_renderRequest = renderRequest;
		_renderResponse = renderResponse;
		_userLocalService = userLocalService;

		_themeDisplay = (ThemeDisplay)httpServletRequest.getAttribute(
			WebKeys.THEME_DISPLAY);
	}

	public CTCollection getCTCollection() {
		return _ctCollection;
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

	public Map<String, Object> getSplitReactData() throws PortalException {
		Map<Long, Document> ctEntryDocuments =
			DisplayContextUtil.getCTEntryDocuments(
				_ctCollection.getCtCollectionId(), _themeDisplay);
		Set<String> conflictKeys = _getConflictKeys();

		JSONArray componentsJSONArray = JSONFactoryUtil.createJSONArray();
		Set<Long> classNameIds = new HashSet<>();
		Set<Long> groupIds = new HashSet<>();
		Set<Long> userIds = new HashSet<>();

		List<List<CTEntry>> componentCTEntriesList =
			_ctCollectionSplitHelper.getComponentCTEntries(
				_ctCollection.getCtCollectionId());

		for (int i = 0; i < componentCTEntriesList.size(); i++) {
			List<CTEntry> ctEntries = componentCTEntriesList.get(i);

			JSONArray ctEntryIdsJSONArray = JSONFactoryUtil.createJSONArray();
			boolean hasConflicts = false;
			Map<Long, Integer> siteCounts = new HashMap<>();
			JSONArray titlesJSONArray = JSONFactoryUtil.createJSONArray();
			Map<Long, Integer> typeCounts = new HashMap<>();
			Map<Long, Integer> userCounts = new HashMap<>();

			for (CTEntry ctEntry : ctEntries) {
				ctEntryIdsJSONArray.put(ctEntry.getCtEntryId());

				if (conflictKeys.contains(
						_getConflictKey(
							ctEntry.getModelClassNameId(),
							ctEntry.getModelClassPK()))) {

					hasConflicts = true;
				}

				Document document = ctEntryDocuments.get(
					ctEntry.getCtEntryId());

				long groupId = 0;

				if (document != null) {
					groupId = GetterUtil.getLong(
						document.getLong(Field.GROUP_ID));
				}

				siteCounts.merge(groupId, 1, Integer::sum);

				if (titlesJSONArray.length() < 3) {
					titlesJSONArray.put(_getTitle(ctEntry, document));
				}

				typeCounts.merge(
					ctEntry.getModelClassNameId(), 1, Integer::sum);
				userCounts.merge(ctEntry.getUserId(), 1, Integer::sum);
			}

			CTEntry rootCTEntry = ctEntries.get(0);

			classNameIds.addAll(typeCounts.keySet());
			groupIds.addAll(siteCounts.keySet());
			userIds.addAll(userCounts.keySet());

			componentsJSONArray.put(
				JSONUtil.put(
					"ctEntryIds", ctEntryIdsJSONArray
				).put(
					"hasConflicts", hasConflicts
				).put(
					"id", String.valueOf(i)
				).put(
					"rootClassNameId",
					String.valueOf(rootCTEntry.getModelClassNameId())
				).put(
					"siteCounts", _toJSONObject(siteCounts)
				).put(
					"titles", titlesJSONArray
				).put(
					"typeCounts", _toJSONObject(typeCounts)
				).put(
					"userCounts", _toJSONObject(userCounts)
				));
		}

		return HashMapBuilder.<String, Object>put(
			"components", componentsJSONArray
		).put(
			"ctCollectionName", _ctCollection.getName()
		).put(
			"nameMaxLength",
			ModelHintsUtil.getMaxLength(CTCollection.class.getName(), "name")
		).put(
			"namespace", _renderResponse.getNamespace()
		).put(
			"redirect", getRedirect()
		).put(
			"siteNames", _getSiteNamesJSONObject(groupIds)
		).put(
			"splitURL",
			PortletURLBuilder.createActionURL(
				_renderResponse
			).setActionName(
				"/change_tracking/split_ct_collection"
			).setParameter(
				"ctCollectionId", _ctCollection.getCtCollectionId()
			).buildString()
		).put(
			"typeNames",
			DisplayContextUtil.getTypeNamesJSONObject(
				classNameIds, _ctDisplayRendererRegistry, _themeDisplay)
		).put(
			"userNames", _getUserNamesJSONObject(userIds)
		).build();
	}

	public Map<String, Object> getStatusReactData() {
		return HashMapBuilder.<String, Object>put(
			"ctCollectionName", _ctCollection.getName()
		).put(
			"getStatusURL",
			ResourceURLBuilder.createResourceURL(
				_renderResponse
			).setParameter(
				"backgroundTaskId",
				ParamUtil.getLong(_renderRequest, "backgroundTaskId")
			).setResourceID(
				"/change_tracking/get_split_ct_collection_status"
			).buildString()
		).put(
			"reviewURL",
			PortletURLBuilder.createRenderURL(
				_renderResponse
			).setMVCRenderCommandName(
				"/change_tracking/view_changes"
			).setParameter(
				"ctCollectionId", _ctCollection.getCtCollectionId()
			).buildString()
		).build();
	}

	private Set<String> _getConflictKeys() throws PortalException {
		Set<String> conflictKeys = new HashSet<>();

		Map<Long, List<ConflictInfo>> conflictInfosMap =
			_ctCollectionLocalService.checkConflicts(_ctCollection);

		for (Map.Entry<Long, List<ConflictInfo>> entry :
				conflictInfosMap.entrySet()) {

			for (ConflictInfo conflictInfo : entry.getValue()) {
				if (!conflictInfo.isResolved()) {
					conflictKeys.add(
						_getConflictKey(
							entry.getKey(),
							conflictInfo.getSourcePrimaryKey()));
				}
			}
		}

		return conflictKeys;
	}

	private String _getConflictKey(long classNameId, long classPK) {
		return StringBundler.concat(classNameId, "-", classPK);
	}

	private JSONObject _getSiteNamesJSONObject(Set<Long> groupIds) {
		JSONObject siteNamesJSONObject = JSONFactoryUtil.createJSONObject();

		for (long groupId : groupIds) {
			Group group = _groupLocalService.fetchGroup(groupId);

			if (group == null) {
				siteNamesJSONObject.put(
					String.valueOf(groupId),
					_language.get(_httpServletRequest, "system"));

				continue;
			}

			try {
				siteNamesJSONObject.put(
					String.valueOf(groupId),
					group.getDescriptiveName(_themeDisplay.getLocale()));
			}
			catch (PortalException portalException) {
				siteNamesJSONObject.put(
					String.valueOf(groupId),
					group.getName(_themeDisplay.getLocale()));
			}
		}

		return siteNamesJSONObject;
	}

	private String _getTitle(CTEntry ctEntry, Document document) {
		if (document != null) {
			String title = document.getString(
				Field.getLocalizedName(_themeDisplay.getLocale(), Field.TITLE));

			if (Validator.isNotNull(title)) {
				return title;
			}
		}

		return _ctDisplayRendererRegistry.getTitle(
			_ctCollection.getCtCollectionId(), ctEntry,
			_themeDisplay.getLocale());
	}

	private JSONObject _getUserNamesJSONObject(Set<Long> userIds) {
		JSONObject userNamesJSONObject = JSONFactoryUtil.createJSONObject();

		for (long userId : userIds) {
			User user = _userLocalService.fetchUser(userId);

			if (user != null) {
				userNamesJSONObject.put(
					String.valueOf(userId), user.getFullName());
			}
		}

		return userNamesJSONObject;
	}

	private JSONObject _toJSONObject(Map<Long, Integer> counts) {
		JSONObject jsonObject = JSONFactoryUtil.createJSONObject();

		for (Map.Entry<Long, Integer> entry : counts.entrySet()) {
			jsonObject.put(String.valueOf(entry.getKey()), entry.getValue());
		}

		return jsonObject;
	}

	private final CTCollection _ctCollection;
	private final CTCollectionLocalService _ctCollectionLocalService;
	private final CTCollectionSplitHelper _ctCollectionSplitHelper;
	private final CTDisplayRendererRegistry _ctDisplayRendererRegistry;
	private final GroupLocalService _groupLocalService;
	private final HttpServletRequest _httpServletRequest;
	private final Language _language;
	private final RenderRequest _renderRequest;
	private final RenderResponse _renderResponse;
	private final ThemeDisplay _themeDisplay;
	private final UserLocalService _userLocalService;

}