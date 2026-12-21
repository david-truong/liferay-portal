/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2025-06
 */

package com.liferay.change.tracking.internal.helper;

import com.liferay.change.tracking.closure.CTClosure;
import com.liferay.change.tracking.closure.CTClosureFactory;
import com.liferay.change.tracking.exception.CTCollectionStatusException;
import com.liferay.change.tracking.exception.CTLocalizedException;
import com.liferay.change.tracking.exception.CTPublishConflictException;
import com.liferay.change.tracking.helper.CTCollectionSplitHelper;
import com.liferay.change.tracking.internal.background.task.CTSplitBackgroundTaskExecutor;
import com.liferay.change.tracking.internal.configuration.CTEntityCacheConfiguration;
import com.liferay.change.tracking.mapping.CTMappingTableInfo;
import com.liferay.change.tracking.model.CTCollection;
import com.liferay.change.tracking.model.CTEntry;
import com.liferay.change.tracking.service.CTCollectionLocalService;
import com.liferay.change.tracking.service.CTEntryLocalService;
import com.liferay.change.tracking.service.CTSchemaVersionLocalService;
import com.liferay.petra.function.transform.TransformUtil;
import com.liferay.petra.lang.SafeCloseable;
import com.liferay.petra.string.StringBundler;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.background.task.model.BackgroundTask;
import com.liferay.portal.background.task.service.BackgroundTaskLocalService;
import com.liferay.portal.configuration.module.configuration.ConfigurationProvider;
import com.liferay.portal.kernel.change.tracking.CTCollectionThreadLocal;
import com.liferay.portal.kernel.exception.PortalException;
import com.liferay.portal.kernel.exception.SystemException;
import com.liferay.portal.kernel.json.JSONArray;
import com.liferay.portal.kernel.json.JSONFactory;
import com.liferay.portal.kernel.json.JSONObject;
import com.liferay.portal.kernel.json.JSONUtil;
import com.liferay.portal.kernel.log.Log;
import com.liferay.portal.kernel.log.LogFactoryUtil;
import com.liferay.portal.kernel.model.Company;
import com.liferay.portal.kernel.model.Group;
import com.liferay.portal.kernel.model.GroupConstants;
import com.liferay.portal.kernel.model.UserGroupRole;
import com.liferay.portal.kernel.model.WorkflowInstanceLink;
import com.liferay.portal.kernel.service.ClassNameLocalService;
import com.liferay.portal.kernel.service.CompanyLocalService;
import com.liferay.portal.kernel.service.GroupLocalService;
import com.liferay.portal.kernel.service.UserGroupRoleLocalService;
import com.liferay.portal.kernel.service.WorkflowInstanceLinkLocalService;
import com.liferay.portal.kernel.transaction.Propagation;
import com.liferay.portal.kernel.transaction.TransactionConfig;
import com.liferay.portal.kernel.transaction.TransactionInvokerUtil;
import com.liferay.portal.kernel.util.HashMapBuilder;
import com.liferay.portal.kernel.util.ListUtil;
import com.liferay.portal.kernel.util.LocaleUtil;

import java.io.Serializable;

import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.Callable;

import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

/**
 * @author David Truong
 */
@Component(service = CTCollectionSplitHelper.class)
public class CTCollectionSplitHelperImpl implements CTCollectionSplitHelper {

	@Override
	public long addSplitCTCollectionBackgroundTask(
			long userId, long ctCollectionId, boolean copyCollaborators,
			JSONArray groupsJSONArray)
		throws PortalException {

		CTCollection ctCollection = _ctCollectionLocalService.getCTCollection(
			ctCollectionId);

		_validate(ctCollection);

		Company company = _companyLocalService.getCompany(
			ctCollection.getCompanyId());

		try (SafeCloseable safeCloseable =
				CTCollectionThreadLocal.setProductionModeWithSafeCloseable()) {

			BackgroundTask backgroundTask =
				_backgroundTaskLocalService.addBackgroundTask(
					userId, company.getGroupId(),
					String.valueOf(ctCollectionId), null,
					CTSplitBackgroundTaskExecutor.class,
					HashMapBuilder.<String, Serializable>put(
						"copyCollaborators", copyCollaborators
					).put(
						"ctCollectionId", ctCollectionId
					).put(
						"groups", groupsJSONArray.toString()
					).build(),
					null);

			return backgroundTask.getBackgroundTaskId();
		}
	}

	@Override
	public List<List<CTEntry>> getComponentCTEntries(long ctCollectionId)
		throws PortalException {

		List<CTEntry> ctEntries = new ArrayList<>(
			_ctEntryLocalService.getCTCollectionCTEntries(ctCollectionId));

		ctEntries.sort(Comparator.comparingLong(CTEntry::getCtEntryId));

		Map<Long, Map<Long, Integer>> indexesMap = new HashMap<>();

		for (int i = 0; i < ctEntries.size(); i++) {
			CTEntry ctEntry = ctEntries.get(i);

			Map<Long, Integer> indexes = indexesMap.computeIfAbsent(
				ctEntry.getModelClassNameId(), key -> new HashMap<>());

			indexes.put(ctEntry.getModelClassPK(), i);
		}

		boolean[] children = new boolean[ctEntries.size()];
		int[] parents = new int[ctEntries.size()];

		for (int i = 0; i < parents.length; i++) {
			parents[i] = i;
		}

		for (int i = 0; i < ctEntries.size(); i++) {
			CTEntry ctEntry = ctEntries.get(i);

			CTClosure ctClosure = _ctClosureFactory.create(
				ctCollectionId, ctEntry.getModelClassNameId());

			Map<Long, List<Long>> childPKsMap = ctClosure.getChildPKsMap(
				ctEntry.getModelClassNameId(), ctEntry.getModelClassPK());

			for (Map.Entry<Long, List<Long>> entry : childPKsMap.entrySet()) {
				for (long childPK : entry.getValue()) {
					Integer index = _getIndex(
						indexesMap, entry.getKey(), childPK);

					if (index == null) {
						continue;
					}

					children[index] = true;

					_union(parents, i, index);
				}
			}
		}

		for (CTMappingTableInfo ctMappingTableInfo :
				_ctCollectionLocalService.getCTMappingTableInfos(
					ctCollectionId)) {

			long leftClassNameId = _classNameLocalService.getClassNameId(
				ctMappingTableInfo.getLeftModelClass());
			long rightClassNameId = _classNameLocalService.getClassNameId(
				ctMappingTableInfo.getRightModelClass());

			for (Map.Entry<Long, Long> entry :
					ListUtil.concat(
						ctMappingTableInfo.getAddedMappings(),
						ctMappingTableInfo.getRemovedMappings())) {

				Integer leftIndex = _getIndex(
					indexesMap, leftClassNameId, entry.getKey());
				Integer rightIndex = _getIndex(
					indexesMap, rightClassNameId, entry.getValue());

				if ((leftIndex != null) && (rightIndex != null)) {
					_union(parents, leftIndex, rightIndex);
				}
			}
		}

		Map<Long, Integer> workflowInstanceLinkIndexes = indexesMap.get(
			_classNameLocalService.getClassNameId(WorkflowInstanceLink.class));

		if (workflowInstanceLinkIndexes != null) {
			try (SafeCloseable safeCloseable =
					CTCollectionThreadLocal.setCTCollectionIdWithSafeCloseable(
						ctCollectionId)) {

				for (Map.Entry<Long, Integer> entry :
						workflowInstanceLinkIndexes.entrySet()) {

					WorkflowInstanceLink workflowInstanceLink =
						_workflowInstanceLinkLocalService.
							fetchWorkflowInstanceLink(entry.getKey());

					if (workflowInstanceLink == null) {
						continue;
					}

					Integer index = _getIndex(
						indexesMap, workflowInstanceLink.getClassNameId(),
						workflowInstanceLink.getClassPK());

					if (index != null) {
						_union(parents, entry.getValue(), index);
					}
				}
			}
		}

		Map<Integer, List<CTEntry>> componentCTEntriesMap =
			new LinkedHashMap<>();

		for (boolean root : new boolean[] {true, false}) {
			for (int i = 0; i < ctEntries.size(); i++) {
				if (children[i] == root) {
					continue;
				}

				List<CTEntry> componentCTEntries =
					componentCTEntriesMap.computeIfAbsent(
						_find(parents, i), key -> new ArrayList<>());

				componentCTEntries.add(ctEntries.get(i));
			}
		}

		return new ArrayList<>(componentCTEntriesMap.values());
	}

	@Override
	public boolean isSplitRecommended(long ctCollectionId)
		throws PortalException {

		CTCollection ctCollection = _ctCollectionLocalService.getCTCollection(
			ctCollectionId);

		if (!ctCollection.isInProgress()) {
			return false;
		}

		if (Objects.equals(
				ctCollection.getScoreSizeClassification(), "large")) {

			return true;
		}

		CTEntityCacheConfiguration ctEntityCacheConfiguration =
			_configurationProvider.getSystemConfiguration(
				CTEntityCacheConfiguration.class);

		int entityCacheThreshold =
			ctEntityCacheConfiguration.entityCacheThreshold();

		if ((entityCacheThreshold > 0) &&
			(_ctEntryLocalService.getCTCollectionCTEntriesCount(
				ctCollectionId) > entityCacheThreshold)) {

			return true;
		}

		return false;
	}

	@Override
	public void mergeCTCollection(
			long fromCTCollectionId, long toCTCollectionId,
			boolean deleteFromCTCollection)
		throws PortalException {

		if (fromCTCollectionId == toCTCollectionId) {
			throw new CTCollectionStatusException(
				StringBundler.concat(
					"Unable to merge change tracking collection ",
					fromCTCollectionId, " into itself"));
		}

		_validate(
			_ctCollectionLocalService.getCTCollection(fromCTCollectionId));
		_validate(_ctCollectionLocalService.getCTCollection(toCTCollectionId));

		_invoke(
			() -> {
				_moveCTEntries(
					fromCTCollectionId, toCTCollectionId,
					_ctEntryLocalService.getCTCollectionCTEntries(
						fromCTCollectionId));

				if (!deleteFromCTCollection) {
					return null;
				}

				CTCollection fromCTCollection =
					_ctCollectionLocalService.getCTCollection(
						fromCTCollectionId);

				if (fromCTCollection.isEmpty()) {
					_ctCollectionLocalService.deleteCTCollection(
						fromCTCollection);
				}

				return null;
			});
	}

	@Override
	public CTCollection moveCTEntries(
			long userId, long fromCTCollectionId, String name,
			String description, boolean copyCollaborators, long[] ctEntryIds)
		throws PortalException {

		CTCollection fromCTCollection =
			_ctCollectionLocalService.getCTCollection(fromCTCollectionId);

		_validate(fromCTCollection);

		Set<Long> ctEntryIdsSet = new HashSet<>();

		for (long ctEntryId : ctEntryIds) {
			ctEntryIdsSet.add(ctEntryId);
		}

		List<CTEntry> ctEntries = new ArrayList<>();

		for (List<CTEntry> componentCTEntries :
				getComponentCTEntries(fromCTCollectionId)) {

			for (CTEntry ctEntry : componentCTEntries) {
				if (ctEntryIdsSet.contains(ctEntry.getCtEntryId())) {
					ctEntries.addAll(componentCTEntries);

					break;
				}
			}
		}

		return _invoke(
			() -> _moveCTEntries(
				userId, fromCTCollection, name, description, copyCollaborators,
				ctEntries));
	}

	@Override
	public JSONArray splitCTCollection(
			long userId, long ctCollectionId, boolean copyCollaborators,
			JSONArray groupsJSONArray)
		throws PortalException {

		CTCollection ctCollection = _ctCollectionLocalService.getCTCollection(
			ctCollectionId);

		_validate(ctCollection);

		List<List<CTEntry>> componentCTEntriesList = getComponentCTEntries(
			ctCollectionId);

		Map<Long, Integer> componentIndexes = new HashMap<>();

		for (int i = 0; i < componentCTEntriesList.size(); i++) {
			for (CTEntry ctEntry : componentCTEntriesList.get(i)) {
				componentIndexes.put(ctEntry.getCtEntryId(), i);
			}
		}

		int[] groupIndexes = new int[componentCTEntriesList.size()];

		Arrays.fill(groupIndexes, -1);

		for (int i = 0; i < groupsJSONArray.length(); i++) {
			JSONObject groupJSONObject = groupsJSONArray.getJSONObject(i);

			JSONArray ctEntryIdsJSONArray = groupJSONObject.getJSONArray(
				"ctEntryIds");

			if (ctEntryIdsJSONArray == null) {
				continue;
			}

			for (int j = 0; j < ctEntryIdsJSONArray.length(); j++) {
				Integer componentIndex = componentIndexes.get(
					ctEntryIdsJSONArray.getLong(j));

				if (componentIndex == null) {
					continue;
				}

				if ((groupIndexes[componentIndex] != -1) &&
					(groupIndexes[componentIndex] != i)) {

					throw new CTLocalizedException(
						StringBundler.concat(
							"Unable to split ", ctCollection.getName(),
							" because two groups contain changes that depend ",
							"on each other"),
						"unable-to-split-x-because-two-groups-contain-" +
							"changes-that-depend-on-each-other",
						ctCollection.getName());
				}

				groupIndexes[componentIndex] = i;
			}
		}

		JSONArray resultsJSONArray = _jsonFactory.createJSONArray();

		for (int i = 0; i < groupsJSONArray.length(); i++) {
			JSONObject groupJSONObject = groupsJSONArray.getJSONObject(i);

			List<CTEntry> ctEntries = new ArrayList<>();

			for (int j = 0; j < groupIndexes.length; j++) {
				if (groupIndexes[j] == i) {
					ctEntries.addAll(componentCTEntriesList.get(j));
				}
			}

			String name = groupJSONObject.getString("name");

			JSONObject resultJSONObject = JSONUtil.put(
				"ctEntriesCount", ctEntries.size()
			).put(
				"name", name
			);

			resultsJSONArray.put(resultJSONObject);

			if (ctEntries.isEmpty()) {
				resultJSONObject.put("error", "empty");

				continue;
			}

			String description = groupJSONObject.getString("description");

			try {
				CTCollection newCTCollection = _invoke(
					() -> _moveCTEntries(
						userId, ctCollection, name, description,
						copyCollaborators, ctEntries));

				resultJSONObject.put(
					"ctCollectionId", newCTCollection.getCtCollectionId());
			}
			catch (Exception exception) {
				_ctClosureFactory.clearCache(ctCollectionId);

				if (_log.isWarnEnabled()) {
					_log.warn(
						StringBundler.concat(
							"Unable to move ", ctEntries.size(),
							" changes from ", ctCollection.getName(), " to ",
							name),
						exception);
				}

				String error = "failed";

				if (exception instanceof CTPublishConflictException) {
					error = "conflict";
				}

				resultJSONObject.put(
					"error", error
				).put(
					"errorMessage", exception.getMessage()
				);
			}
		}

		return resultsJSONArray;
	}

	private void _copyCollaborators(
			CTCollection fromCTCollection, CTCollection toCTCollection)
		throws PortalException {

		long classNameId = _classNameLocalService.getClassNameId(
			CTCollection.class);

		try (SafeCloseable safeCloseable =
				CTCollectionThreadLocal.setProductionModeWithSafeCloseable()) {

			Group fromGroup = _groupLocalService.fetchGroup(
				fromCTCollection.getCompanyId(), classNameId,
				fromCTCollection.getCtCollectionId());

			if (fromGroup == null) {
				return;
			}

			List<UserGroupRole> userGroupRoles =
				_userGroupRoleLocalService.getUserGroupRolesByGroup(
					fromGroup.getGroupId());

			if (userGroupRoles.isEmpty()) {
				return;
			}

			Group toGroup = _groupLocalService.addGroup(
				StringPool.BLANK, toCTCollection.getUserId(),
				GroupConstants.DEFAULT_PARENT_GROUP_ID,
				CTCollection.class.getName(),
				toCTCollection.getCtCollectionId(),
				GroupConstants.DEFAULT_LIVE_GROUP_ID,
				HashMapBuilder.put(
					LocaleUtil.getDefault(), toCTCollection.getName()
				).build(),
				null, GroupConstants.TYPE_SITE_PRIVATE, null, false,
				GroupConstants.DEFAULT_MEMBERSHIP_RESTRICTION, null, false,
				false, true, null);

			for (UserGroupRole userGroupRole : userGroupRoles) {
				_userGroupRoleLocalService.addUserGroupRole(
					userGroupRole.getUserId(), toGroup.getGroupId(),
					userGroupRole.getRoleId());
			}
		}
	}

	private int _find(int[] parents, int index) {
		int rootIndex = index;

		while (parents[rootIndex] != rootIndex) {
			parents[rootIndex] = parents[parents[rootIndex]];

			rootIndex = parents[rootIndex];
		}

		return rootIndex;
	}

	private Integer _getIndex(
		Map<Long, Map<Long, Integer>> indexesMap, long classNameId,
		long classPK) {

		Map<Long, Integer> indexes = indexesMap.get(classNameId);

		if (indexes == null) {
			return null;
		}

		return indexes.get(classPK);
	}

	private List<CTEntry> _getRootCTEntries(
		long ctCollectionId, List<CTEntry> ctEntries) {

		Set<Map.Entry<Long, Long>> childEntries = new HashSet<>();

		for (CTEntry ctEntry : ctEntries) {
			CTClosure ctClosure = _ctClosureFactory.create(
				ctCollectionId, ctEntry.getModelClassNameId());

			Map<Long, List<Long>> childPKsMap = ctClosure.getChildPKsMap(
				ctEntry.getModelClassNameId(), ctEntry.getModelClassPK());

			for (Map.Entry<Long, List<Long>> entry : childPKsMap.entrySet()) {
				for (long childPK : entry.getValue()) {
					childEntries.add(
						new AbstractMap.SimpleImmutableEntry<>(
							entry.getKey(), childPK));
				}
			}
		}

		List<CTEntry> rootCTEntries = TransformUtil.transform(
			ctEntries,
			ctEntry -> {
				if (childEntries.contains(
						new AbstractMap.SimpleImmutableEntry<>(
							ctEntry.getModelClassNameId(),
							ctEntry.getModelClassPK()))) {

					return null;
				}

				return ctEntry;
			});

		if (rootCTEntries.isEmpty()) {
			return ctEntries;
		}

		return rootCTEntries;
	}

	private <T> T _invoke(Callable<T> callable) throws PortalException {
		try {
			return TransactionInvokerUtil.invoke(_transactionConfig, callable);
		}
		catch (PortalException portalException) {
			throw portalException;
		}
		catch (Throwable throwable) {
			throw new SystemException(throwable);
		}
	}

	private CTCollection _moveCTEntries(
			long userId, CTCollection fromCTCollection, String name,
			String description, boolean copyCollaborators,
			List<CTEntry> ctEntries)
		throws PortalException {

		CTCollection toCTCollection = _ctCollectionLocalService.addCTCollection(
			null, fromCTCollection.getCompanyId(), userId,
			fromCTCollection.getCtRemoteId(), name, description);

		if (copyCollaborators) {
			_copyCollaborators(fromCTCollection, toCTCollection);
		}

		_moveCTEntries(
			fromCTCollection.getCtCollectionId(),
			toCTCollection.getCtCollectionId(), ctEntries);

		return toCTCollection;
	}

	private void _moveCTEntries(
			long fromCTCollectionId, long toCTCollectionId,
			List<CTEntry> ctEntries)
		throws PortalException {

		if (ctEntries.isEmpty()) {
			return;
		}

		_ctCollectionLocalService.moveCTEntries(
			fromCTCollectionId, toCTCollectionId,
			_getRootCTEntries(fromCTCollectionId, ctEntries));

		List<CTEntry> remainingCTEntries = new ArrayList<>();

		for (CTEntry ctEntry : ctEntries) {
			CTEntry latestCTEntry = _ctEntryLocalService.fetchCTEntry(
				ctEntry.getCtEntryId());

			if ((latestCTEntry != null) &&
				(latestCTEntry.getCtCollectionId() == fromCTCollectionId)) {

				remainingCTEntries.add(latestCTEntry);
			}
		}

		if (!remainingCTEntries.isEmpty()) {
			_ctCollectionLocalService.moveCTEntries(
				fromCTCollectionId, toCTCollectionId, remainingCTEntries);
		}
	}

	private void _union(int[] parents, int index1, int index2) {
		parents[_find(parents, index1)] = _find(parents, index2);
	}

	private void _validate(CTCollection ctCollection) throws PortalException {
		if (!ctCollection.isInProgress()) {
			throw new CTCollectionStatusException(
				StringBundler.concat(
					"Change tracking collection ",
					ctCollection.getCtCollectionId(), " is not in progress"));
		}

		if (!_ctSchemaVersionLocalService.isLatestCTSchemaVersion(
				ctCollection.getSchemaVersionId())) {

			throw new CTLocalizedException(
				StringBundler.concat(
					"Unable to split or merge ", ctCollection.getName(),
					" because it is out of date with the current release"),
				"unable-to-move-changes-because-x-is-out-of-date-with-the-" +
					"current-release",
				ctCollection.getName());
		}
	}

	private static final Log _log = LogFactoryUtil.getLog(
		CTCollectionSplitHelperImpl.class);

	private static final TransactionConfig _transactionConfig =
		TransactionConfig.Factory.create(
			Propagation.REQUIRES_NEW, new Class<?>[] {Exception.class});

	@Reference
	private BackgroundTaskLocalService _backgroundTaskLocalService;

	@Reference
	private ClassNameLocalService _classNameLocalService;

	@Reference
	private CompanyLocalService _companyLocalService;

	@Reference
	private ConfigurationProvider _configurationProvider;

	@Reference
	private CTClosureFactory _ctClosureFactory;

	@Reference
	private CTCollectionLocalService _ctCollectionLocalService;

	@Reference
	private CTEntryLocalService _ctEntryLocalService;

	@Reference
	private CTSchemaVersionLocalService _ctSchemaVersionLocalService;

	@Reference
	private GroupLocalService _groupLocalService;

	@Reference
	private JSONFactory _jsonFactory;

	@Reference
	private UserGroupRoleLocalService _userGroupRoleLocalService;

	@Reference
	private WorkflowInstanceLinkLocalService _workflowInstanceLinkLocalService;

}