/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.change.tracking.web.internal.display.context;

import com.liferay.change.tracking.constants.CTActionKeys;
import com.liferay.change.tracking.constants.CTConstants;
import com.liferay.change.tracking.model.CTCollection;
import com.liferay.change.tracking.model.CTEntry;
import com.liferay.change.tracking.service.CTCollectionLocalService;
import com.liferay.change.tracking.service.CTEntryLocalService;
import com.liferay.change.tracking.service.CTSchemaVersionLocalService;
import com.liferay.change.tracking.spi.display.CTDisplayRendererRegistry;
import com.liferay.change.tracking.web.internal.helper.PublicationRevertHelper;
import com.liferay.change.tracking.web.internal.security.permission.resource.CTPermission;
import com.liferay.petra.string.StringBundler;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.kernel.change.tracking.sql.CTSQLModeThreadLocal;
import com.liferay.portal.kernel.exception.PortalException;
import com.liferay.portal.kernel.json.JSONArray;
import com.liferay.portal.kernel.json.JSONFactoryUtil;
import com.liferay.portal.kernel.json.JSONObject;
import com.liferay.portal.kernel.json.JSONUtil;
import com.liferay.portal.kernel.language.Language;
import com.liferay.portal.kernel.model.BaseModel;
import com.liferay.portal.kernel.model.Group;
import com.liferay.portal.kernel.model.GroupedModel;
import com.liferay.portal.kernel.portlet.url.builder.PortletURLBuilder;
import com.liferay.portal.kernel.service.GroupLocalService;
import com.liferay.portal.kernel.theme.ThemeDisplay;
import com.liferay.portal.kernel.util.HashMapBuilder;
import com.liferay.portal.kernel.util.ParamUtil;
import com.liferay.portal.kernel.util.Validator;
import com.liferay.portal.kernel.util.WebKeys;
import com.liferay.portal.kernel.workflow.WorkflowConstants;

import jakarta.portlet.RenderRequest;
import jakarta.portlet.RenderResponse;

import jakarta.servlet.http.HttpServletRequest;

import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * @author David Truong
 */
public class ViewRevertDisplayContext {

	public ViewRevertDisplayContext(
		CTCollection ctCollection,
		CTCollectionLocalService ctCollectionLocalService,
		CTDisplayRendererRegistry ctDisplayRendererRegistry,
		CTEntryLocalService ctEntryLocalService,
		CTSchemaVersionLocalService ctSchemaVersionLocalService,
		GroupLocalService groupLocalService,
		HttpServletRequest httpServletRequest, Language language,
		PublicationRevertHelper publicationRevertHelper,
		RenderRequest renderRequest, RenderResponse renderResponse) {

		_ctCollection = ctCollection;
		_ctCollectionLocalService = ctCollectionLocalService;
		_ctDisplayRendererRegistry = ctDisplayRendererRegistry;
		_ctEntryLocalService = ctEntryLocalService;
		_ctSchemaVersionLocalService = ctSchemaVersionLocalService;
		_groupLocalService = groupLocalService;
		_httpServletRequest = httpServletRequest;
		_language = language;
		_publicationRevertHelper = publicationRevertHelper;
		_renderRequest = renderRequest;
		_renderResponse = renderResponse;

		_themeDisplay = (ThemeDisplay)httpServletRequest.getAttribute(
			WebKeys.THEME_DISPLAY);
	}

	public JSONArray getChangesJSONArray() throws PortalException {
		if (_changesJSONArray != null) {
			return _changesJSONArray;
		}

		Set<String> laterPublishedModelKeys = new HashSet<>();

		for (CTEntry ctEntry : _getLaterPublishedCTEntries()) {
			laterPublishedModelKeys.add(_getModelKey(ctEntry));
		}

		_changesJSONArray = JSONFactoryUtil.createJSONArray();

		for (CTEntry ctEntry :
				_ctEntryLocalService.getCTCollectionCTEntries(
					_ctCollection.getCtCollectionId())) {

			_changesJSONArray.put(
				_getChangeJSONObject(
					laterPublishedModelKeys.contains(_getModelKey(ctEntry)),
					ctEntry));
		}

		return _changesJSONArray;
	}

	public JSONArray getConflictsJSONArray() throws PortalException {
		if (_conflictsJSONArray != null) {
			return _conflictsJSONArray;
		}

		_conflictsJSONArray = JSONFactoryUtil.createJSONArray();

		Map<Long, CTCollection> ctCollections = new HashMap<>();

		for (CTEntry ctEntry : _getLaterPublishedCTEntries()) {
			CTCollection ctCollection = ctCollections.get(
				ctEntry.getCtCollectionId());

			if (ctCollection == null) {
				ctCollection = _ctCollectionLocalService.getCTCollection(
					ctEntry.getCtCollectionId());

				ctCollections.put(
					ctCollection.getCtCollectionId(), ctCollection);
			}

			Date statusDate = ctCollection.getStatusDate();

			_conflictsJSONArray.put(
				JSONUtil.put(
					"ctCollectionId", ctCollection.getCtCollectionId()
				).put(
					"ctCollectionName", ctCollection.getName()
				).put(
					"modelKey", _getModelKey(ctEntry)
				).put(
					"timeDescription",
					_language.getTimeDescription(
						_httpServletRequest,
						System.currentTimeMillis() - statusDate.getTime(),
						true)
				).put(
					"viewURL",
					PortletURLBuilder.createRenderURL(
						_renderResponse
					).setMVCRenderCommandName(
						"/change_tracking/view_changes"
					).setParameter(
						"ctCollectionId", ctCollection.getCtCollectionId()
					).buildString()
				));
		}

		return _conflictsJSONArray;
	}

	public CTCollection getCtCollection() {
		return _ctCollection;
	}

	public String getErrorMessage() {
		if (_ctCollection.getStatus() != WorkflowConstants.STATUS_APPROVED) {
			return _language.format(
				_httpServletRequest,
				"unable-to-revert-x-because-it-is-not-published",
				_ctCollection.getName(), false);
		}

		if (!CTPermission.contains(
				_themeDisplay.getPermissionChecker(),
				CTActionKeys.ADD_PUBLICATION)) {

			return _language.get(
				_httpServletRequest,
				"you-do-not-have-permission-to-revert-this-publication");
		}

		if (!_ctSchemaVersionLocalService.isLatestCTSchemaVersion(
				_ctCollection.getSchemaVersionId())) {

			return _language.format(
				_httpServletRequest,
				"unable-to-revert-x-because-it-is-out-of-date-with-the-" +
					"current-release",
				_ctCollection.getName(), false);
		}

		return null;
	}

	public Map<String, Object> getReactData() {
		String errorMessage = getErrorMessage();

		return HashMapBuilder.<String, Object>put(
			"changes",
			() -> {
				if (errorMessage != null) {
					return JSONFactoryUtil.createJSONArray();
				}

				return getChangesJSONArray();
			}
		).put(
			"conflicts",
			() -> {
				if (errorMessage != null) {
					return JSONFactoryUtil.createJSONArray();
				}

				return getConflictsJSONArray();
			}
		).put(
			"ctCollectionId", _ctCollection.getCtCollectionId()
		).put(
			"defaultName",
			StringBundler.concat(
				_language.get(_httpServletRequest, "revert"), " \"",
				_ctCollection.getName(), "\"")
		).put(
			"errorMessage", errorMessage
		).put(
			"namespace", _renderResponse.getNamespace()
		).put(
			"redirect", getRedirect()
		).put(
			"revertURL",
			() -> {
				if (errorMessage != null) {
					return null;
				}

				return PortletURLBuilder.createActionURL(
					_renderResponse
				).setActionName(
					"/change_tracking/undo_ct_collection"
				).buildString();
			}
		).build();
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

	private <T extends BaseModel<T>> JSONObject _getChangeJSONObject(
			boolean conflict, CTEntry ctEntry)
		throws PortalException {

		long ctCollectionId = _ctDisplayRendererRegistry.getCtCollectionId(
			_ctCollection, ctEntry);

		CTSQLModeThreadLocal.CTSQLMode ctSQLMode =
			_ctDisplayRendererRegistry.getCTSQLMode(ctCollectionId, ctEntry);

		T model = _ctDisplayRendererRegistry.fetchCTModel(
			ctCollectionId, ctSQLMode, ctEntry.getModelClassNameId(),
			ctEntry.getModelClassPK());

		String typeName = _ctDisplayRendererRegistry.getTypeName(
			_themeDisplay.getLocale(), ctEntry.getModelClassNameId());

		return JSONUtil.put(
			"changeType", _getRevertedChangeType(ctEntry.getChangeType())
		).put(
			"conflict", conflict
		).put(
			"ctEntryId", ctEntry.getCtEntryId()
		).put(
			"hideable",
			(model != null) &&
			_ctDisplayRendererRegistry.isHideable(
				model, ctEntry.getModelClassNameId())
		).put(
			"modelKey", _getModelKey(ctEntry)
		).put(
			"siteName", _getSiteName(model)
		).put(
			"title",
			() -> {
				if (model == null) {
					return StringBundler.concat(
						typeName, StringPool.SPACE, ctEntry.getModelClassPK());
				}

				return _ctDisplayRendererRegistry.getTitle(
					ctCollectionId, ctSQLMode, _themeDisplay.getLocale(), model,
					ctEntry.getModelClassNameId());
			}
		).put(
			"typeName", typeName
		);
	}

	private List<CTEntry> _getLaterPublishedCTEntries() {
		if (_laterPublishedCTEntries != null) {
			return _laterPublishedCTEntries;
		}

		_laterPublishedCTEntries =
			_publicationRevertHelper.getLaterPublishedCTEntries(_ctCollection);

		return _laterPublishedCTEntries;
	}

	private String _getModelKey(CTEntry ctEntry) {
		return StringBundler.concat(
			ctEntry.getModelClassNameId(), StringPool.DASH,
			ctEntry.getModelClassPK());
	}

	private int _getRevertedChangeType(int changeType) {
		if (changeType == CTConstants.CT_CHANGE_TYPE_ADDITION) {
			return CTConstants.CT_CHANGE_TYPE_DELETION;
		}
		else if (changeType == CTConstants.CT_CHANGE_TYPE_DELETION) {
			return CTConstants.CT_CHANGE_TYPE_ADDITION;
		}

		return changeType;
	}

	private <T extends BaseModel<T>> String _getSiteName(T model) {
		if (!(model instanceof GroupedModel)) {
			return _language.get(_themeDisplay.getLocale(), "system");
		}

		GroupedModel groupedModel = (GroupedModel)model;

		Group group = _groupLocalService.fetchGroup(groupedModel.getGroupId());

		if (group == null) {
			return _language.get(_themeDisplay.getLocale(), "global");
		}

		return group.getName(_themeDisplay.getLocale());
	}

	private JSONArray _changesJSONArray;
	private JSONArray _conflictsJSONArray;
	private final CTCollection _ctCollection;
	private final CTCollectionLocalService _ctCollectionLocalService;
	private final CTDisplayRendererRegistry _ctDisplayRendererRegistry;
	private final CTEntryLocalService _ctEntryLocalService;
	private final CTSchemaVersionLocalService _ctSchemaVersionLocalService;
	private final GroupLocalService _groupLocalService;
	private final HttpServletRequest _httpServletRequest;
	private final Language _language;
	private List<CTEntry> _laterPublishedCTEntries;
	private final PublicationRevertHelper _publicationRevertHelper;
	private final RenderRequest _renderRequest;
	private final RenderResponse _renderResponse;
	private final ThemeDisplay _themeDisplay;

}