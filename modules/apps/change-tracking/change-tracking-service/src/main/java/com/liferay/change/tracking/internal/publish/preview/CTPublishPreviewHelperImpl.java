/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.change.tracking.internal.publish.preview;

import com.liferay.change.tracking.conflict.ConflictInfo;
import com.liferay.change.tracking.constants.CTConstants;
import com.liferay.change.tracking.internal.CTServiceRegistry;
import com.liferay.change.tracking.model.CTCollection;
import com.liferay.change.tracking.model.CTEntry;
import com.liferay.change.tracking.publish.preview.CTPublishPreview;
import com.liferay.change.tracking.publish.preview.CTPublishPreviewChangeCount;
import com.liferay.change.tracking.publish.preview.CTPublishPreviewConflict;
import com.liferay.change.tracking.publish.preview.CTPublishPreviewFriendlyURLChange;
import com.liferay.change.tracking.publish.preview.CTPublishPreviewHelper;
import com.liferay.change.tracking.service.CTCollectionLocalService;
import com.liferay.change.tracking.service.CTEntryLocalService;
import com.liferay.change.tracking.service.CTSchemaVersionLocalService;
import com.liferay.petra.function.transform.TransformUtil;
import com.liferay.petra.string.StringBundler;
import com.liferay.portal.kernel.change.tracking.CTColumnResolutionType;
import com.liferay.portal.kernel.dao.jdbc.CurrentConnectionUtil;
import com.liferay.portal.kernel.dao.orm.ORMException;
import com.liferay.portal.kernel.exception.PortalException;
import com.liferay.portal.kernel.model.LayoutFriendlyURL;
import com.liferay.portal.kernel.search.IndexStatusManagerThreadLocal;
import com.liferay.portal.kernel.service.ClassNameLocalService;
import com.liferay.portal.kernel.service.change.tracking.CTService;
import com.liferay.portal.kernel.service.persistence.change.tracking.CTPersistence;
import com.liferay.portal.kernel.transaction.Propagation;
import com.liferay.portal.kernel.transaction.TransactionConfig;
import com.liferay.portal.kernel.transaction.TransactionInvokerUtil;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.ResourceBundle;
import java.util.Set;

import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

/**
 * @author David Truong
 */
@Component(service = CTPublishPreviewHelper.class)
public class CTPublishPreviewHelperImpl implements CTPublishPreviewHelper {

	@Override
	public CTPublishPreview getCTPublishPreview(
			long ctCollectionId, Locale locale)
		throws PortalException {

		boolean indexReadOnly = IndexStatusManagerThreadLocal.isIndexReadOnly();

		IndexStatusManagerThreadLocal.setIndexReadOnly(true);

		try {
			return TransactionInvokerUtil.invoke(
				_transactionConfig,
				() -> {
					throw new RollbackException(
						_getCTPublishPreview(ctCollectionId, locale));
				});
		}
		catch (RollbackException rollbackException) {
			return rollbackException.getCTPublishPreview();
		}
		catch (PortalException portalException) {
			throw portalException;
		}
		catch (Throwable throwable) {
			throw new PortalException(throwable);
		}
		finally {
			IndexStatusManagerThreadLocal.setIndexReadOnly(indexReadOnly);
		}
	}

	private CTPersistence<?> _getCTPersistence(long modelClassNameId) {
		CTService<?> ctService = _ctServiceRegistry.getCTService(
			modelClassNameId);

		if (ctService == null) {
			return null;
		}

		return ctService.getCTPersistence();
	}

	private CTPublishPreview _getCTPublishPreview(
			long ctCollectionId, Locale locale)
		throws PortalException {

		CTCollection ctCollection = _ctCollectionLocalService.getCTCollection(
			ctCollectionId);

		Map<Long, String> publicationFriendlyURLs = _getPublicationFriendlyURLs(
			ctCollectionId);

		List<CTPublishPreviewConflict> ctPublishPreviewConflicts =
			_getCTPublishPreviewConflicts(ctCollection, locale);

		Set<Long> plids = new LinkedHashSet<>();

		return new CTPublishPreview(
			_getCTPublishPreviewChangeCounts(ctCollectionId, plids),
			ctPublishPreviewConflicts,
			_getCTPublishPreviewFriendlyURLChanges(
				ctCollectionId, publicationFriendlyURLs),
			_ctSchemaVersionLocalService.isLatestCTSchemaVersion(
				ctCollection.getSchemaVersionId()),
			plids);
	}

	private List<CTPublishPreviewChangeCount> _getCTPublishPreviewChangeCounts(
		long ctCollectionId, Set<Long> plids) {

		Map<Long, List<CTEntry>> ctEntriesMap = new LinkedHashMap<>();

		for (CTEntry ctEntry :
				_ctEntryLocalService.getCTCollectionCTEntries(ctCollectionId)) {

			List<CTEntry> ctEntries = ctEntriesMap.computeIfAbsent(
				ctEntry.getModelClassNameId(), key -> new ArrayList<>());

			ctEntries.add(ctEntry);
		}

		Map<Map.Entry<Long, Long>, int[]> changeCountsMap =
			new LinkedHashMap<>();

		for (Map.Entry<Long, List<CTEntry>> entry : ctEntriesMap.entrySet()) {
			Map<Long, long[]> groupIdsAndPlids = _getGroupIdsAndPlids(
				ctCollectionId, entry.getKey());

			for (CTEntry ctEntry : entry.getValue()) {
				long groupId = 0;

				long[] groupIdAndPlid = groupIdsAndPlids.get(
					ctEntry.getModelClassPK());

				if (groupIdAndPlid != null) {
					groupId = groupIdAndPlid[0];

					if (groupIdAndPlid[1] > 0) {
						plids.add(groupIdAndPlid[1]);
					}
				}

				int[] changeCounts = changeCountsMap.computeIfAbsent(
					new AbstractMap.SimpleImmutableEntry<>(
						groupId, entry.getKey()),
					key -> new int[3]);

				if (ctEntry.getChangeType() ==
						CTConstants.CT_CHANGE_TYPE_ADDITION) {

					changeCounts[0]++;
				}
				else if (ctEntry.getChangeType() ==
							CTConstants.CT_CHANGE_TYPE_DELETION) {

					changeCounts[1]++;
				}
				else {
					changeCounts[2]++;
				}
			}
		}

		return TransformUtil.transform(
			changeCountsMap.entrySet(),
			entry -> {
				Map.Entry<Long, Long> key = entry.getKey();
				int[] changeCounts = entry.getValue();

				return new CTPublishPreviewChangeCount(
					changeCounts[0], changeCounts[1], key.getKey(),
					key.getValue(), changeCounts[2]);
			});
	}

	private List<CTPublishPreviewConflict> _getCTPublishPreviewConflicts(
			CTCollection ctCollection, Locale locale)
		throws PortalException {

		List<CTPublishPreviewConflict> ctPublishPreviewConflicts =
			new ArrayList<>();

		Map<Long, List<ConflictInfo>> conflictInfosMap =
			_ctCollectionLocalService.checkConflicts(ctCollection);

		for (Map.Entry<Long, List<ConflictInfo>> entry :
				conflictInfosMap.entrySet()) {

			for (ConflictInfo conflictInfo : entry.getValue()) {
				ResourceBundle resourceBundle = conflictInfo.getResourceBundle(
					locale);

				ctPublishPreviewConflicts.add(
					new CTPublishPreviewConflict(
						conflictInfo.getConflictDescription(resourceBundle),
						entry.getKey(),
						conflictInfo.getResolutionDescription(resourceBundle),
						conflictInfo.isResolved(),
						conflictInfo.getSourcePrimaryKey(),
						conflictInfo.getTargetPrimaryKey()));
			}
		}

		return ctPublishPreviewConflicts;
	}

	private List<CTPublishPreviewFriendlyURLChange>
		_getCTPublishPreviewFriendlyURLChanges(
			long ctCollectionId, Map<Long, String> publicationFriendlyURLs) {

		long modelClassNameId = _classNameLocalService.getClassNameId(
			LayoutFriendlyURL.class);

		CTPersistence<?> ctPersistence = _getCTPersistence(modelClassNameId);

		if (ctPersistence == null) {
			return Collections.emptyList();
		}

		String primaryKeyName = _getPrimaryKeyName(ctPersistence);

		Connection connection = CurrentConnectionUtil.getConnection(
			ctPersistence.getDataSource());

		try (PreparedStatement preparedStatement = connection.prepareStatement(
				StringBundler.concat(
					"select CTEntry.modelClassPK, publication.groupId, ",
					"publication.plid, publication.privateLayout, ",
					"publication.languageId, publication.friendlyURL, ",
					"production.groupId, production.plid, ",
					"production.privateLayout, production.languageId, ",
					"production.friendlyURL from CTEntry left join ",
					ctPersistence.getTableName(), " publication on ",
					"publication.", primaryKeyName, " = CTEntry.modelClassPK ",
					"and publication.ctCollectionId = ? left join ",
					ctPersistence.getTableName(), " production on production.",
					primaryKeyName, " = CTEntry.modelClassPK and production.",
					"ctCollectionId = ? where CTEntry.ctCollectionId = ? and ",
					"CTEntry.modelClassNameId = ?"))) {

			preparedStatement.setLong(1, ctCollectionId);
			preparedStatement.setLong(
				2, CTConstants.CT_COLLECTION_ID_PRODUCTION);
			preparedStatement.setLong(3, ctCollectionId);
			preparedStatement.setLong(4, modelClassNameId);

			List<CTPublishPreviewFriendlyURLChange>
				ctPublishPreviewFriendlyURLChanges = new ArrayList<>();

			try (ResultSet resultSet = preparedStatement.executeQuery()) {
				while (resultSet.next()) {
					String productionFriendlyURL = resultSet.getString(11);
					String publicationFriendlyURL = resultSet.getString(6);

					if (Objects.equals(
							productionFriendlyURL, publicationFriendlyURL)) {

						continue;
					}

					boolean automaticallyResolved = false;
					int index = 2;

					if (publicationFriendlyURL == null) {
						index = 7;
					}
					else {
						long primaryKey = resultSet.getLong(1);

						if (publicationFriendlyURLs.containsKey(primaryKey) &&
							!Objects.equals(
								publicationFriendlyURLs.get(primaryKey),
								publicationFriendlyURL)) {

							automaticallyResolved = true;
						}
					}

					ctPublishPreviewFriendlyURLChanges.add(
						new CTPublishPreviewFriendlyURLChange(
							automaticallyResolved, resultSet.getLong(index),
							resultSet.getString(index + 3),
							resultSet.getLong(index + 1),
							resultSet.getBoolean(index + 2),
							productionFriendlyURL, publicationFriendlyURL));
				}
			}

			return ctPublishPreviewFriendlyURLChanges;
		}
		catch (SQLException sqlException) {
			throw new ORMException(sqlException);
		}
	}

	private Map<Long, long[]> _getGroupIdsAndPlids(
		long ctCollectionId, long modelClassNameId) {

		CTPersistence<?> ctPersistence = _getCTPersistence(modelClassNameId);

		if (ctPersistence == null) {
			return Collections.emptyMap();
		}

		Map<String, Integer> tableColumnsMap =
			ctPersistence.getTableColumnsMap();

		boolean hasGroupId = tableColumnsMap.containsKey("groupId");
		boolean hasPlid = tableColumnsMap.containsKey("plid");

		if (!hasGroupId && !hasPlid) {
			return Collections.emptyMap();
		}

		String primaryKeyName = _getPrimaryKeyName(ctPersistence);

		StringBundler sb = new StringBundler(22);

		sb.append("select modelTable.");
		sb.append(primaryKeyName);

		if (hasGroupId) {
			sb.append(", modelTable.groupId");
		}

		if (hasPlid && !primaryKeyName.equals("plid")) {
			sb.append(", modelTable.plid");
		}

		sb.append(" from ");
		sb.append(ctPersistence.getTableName());
		sb.append(" modelTable inner join CTEntry on CTEntry.modelClassPK = ");
		sb.append("modelTable.");
		sb.append(primaryKeyName);
		sb.append(" where CTEntry.ctCollectionId = ? and CTEntry.");
		sb.append("modelClassNameId = ? and ((CTEntry.changeType = ? and ");
		sb.append("modelTable.ctCollectionId = ?) or (CTEntry.changeType != ");
		sb.append("? and modelTable.ctCollectionId = ?))");

		Connection connection = CurrentConnectionUtil.getConnection(
			ctPersistence.getDataSource());

		try (PreparedStatement preparedStatement = connection.prepareStatement(
				sb.toString())) {

			preparedStatement.setLong(1, ctCollectionId);
			preparedStatement.setLong(2, modelClassNameId);
			preparedStatement.setInt(3, CTConstants.CT_CHANGE_TYPE_DELETION);
			preparedStatement.setLong(
				4, CTConstants.CT_COLLECTION_ID_PRODUCTION);
			preparedStatement.setInt(5, CTConstants.CT_CHANGE_TYPE_DELETION);
			preparedStatement.setLong(6, ctCollectionId);

			Map<Long, long[]> groupIdsAndPlids = new HashMap<>();

			try (ResultSet resultSet = preparedStatement.executeQuery()) {
				while (resultSet.next()) {
					long groupId = 0;

					if (hasGroupId) {
						groupId = resultSet.getLong("groupId");
					}

					long plid = 0;

					if (hasPlid) {
						plid = resultSet.getLong("plid");
					}

					groupIdsAndPlids.put(
						resultSet.getLong(primaryKeyName),
						new long[] {groupId, plid});
				}
			}

			return groupIdsAndPlids;
		}
		catch (SQLException sqlException) {
			throw new ORMException(sqlException);
		}
	}

	private String _getPrimaryKeyName(CTPersistence<?> ctPersistence) {
		Set<String> primaryKeyNames = ctPersistence.getCTColumnNames(
			CTColumnResolutionType.PK);

		if (primaryKeyNames.size() != 1) {
			throw new IllegalArgumentException(
				StringBundler.concat(
					"{ctPersistence=", ctPersistence, ", primaryKeyNames=",
					primaryKeyNames, "}"));
		}

		Iterator<String> iterator = primaryKeyNames.iterator();

		return iterator.next();
	}

	private Map<Long, String> _getPublicationFriendlyURLs(
		long ctCollectionId) {

		long modelClassNameId = _classNameLocalService.getClassNameId(
			LayoutFriendlyURL.class);

		CTPersistence<?> ctPersistence = _getCTPersistence(modelClassNameId);

		if (ctPersistence == null) {
			return Collections.emptyMap();
		}

		String primaryKeyName = _getPrimaryKeyName(ctPersistence);

		Connection connection = CurrentConnectionUtil.getConnection(
			ctPersistence.getDataSource());

		try (PreparedStatement preparedStatement = connection.prepareStatement(
				StringBundler.concat(
					"select publication.", primaryKeyName,
					", publication.friendlyURL from ",
					ctPersistence.getTableName(), " publication inner join ",
					"CTEntry on CTEntry.modelClassPK = publication.",
					primaryKeyName, " where CTEntry.ctCollectionId = ? and ",
					"CTEntry.modelClassNameId = ? and publication.",
					"ctCollectionId = ?"))) {

			preparedStatement.setLong(1, ctCollectionId);
			preparedStatement.setLong(2, modelClassNameId);
			preparedStatement.setLong(3, ctCollectionId);

			Map<Long, String> publicationFriendlyURLs = new HashMap<>();

			try (ResultSet resultSet = preparedStatement.executeQuery()) {
				while (resultSet.next()) {
					publicationFriendlyURLs.put(
						resultSet.getLong(1), resultSet.getString(2));
				}
			}

			return publicationFriendlyURLs;
		}
		catch (SQLException sqlException) {
			throw new ORMException(sqlException);
		}
	}

	private static final TransactionConfig _transactionConfig =
		TransactionConfig.Factory.create(
			Propagation.REQUIRES_NEW, new Class<?>[] {Exception.class});

	@Reference
	private ClassNameLocalService _classNameLocalService;

	@Reference
	private CTCollectionLocalService _ctCollectionLocalService;

	@Reference
	private CTEntryLocalService _ctEntryLocalService;

	@Reference
	private CTSchemaVersionLocalService _ctSchemaVersionLocalService;

	@Reference
	private CTServiceRegistry _ctServiceRegistry;

	private static class RollbackException extends Exception {

		public CTPublishPreview getCTPublishPreview() {
			return _ctPublishPreview;
		}

		private RollbackException(CTPublishPreview ctPublishPreview) {
			_ctPublishPreview = ctPublishPreview;
		}

		private final CTPublishPreview _ctPublishPreview;

	}

}
