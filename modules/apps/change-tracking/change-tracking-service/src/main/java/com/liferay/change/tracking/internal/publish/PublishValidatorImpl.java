/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.change.tracking.internal.publish;

import com.liferay.change.tracking.conflict.ConflictInfo;
import com.liferay.change.tracking.constants.CTConstants;
import com.liferay.change.tracking.exception.CTPublishBlockedException;
import com.liferay.change.tracking.internal.CTServiceRegistry;
import com.liferay.change.tracking.model.CTCollection;
import com.liferay.change.tracking.model.CTEntry;
import com.liferay.change.tracking.model.CTEntryTable;
import com.liferay.change.tracking.publish.PublishBlocker;
import com.liferay.change.tracking.publish.PublishValidator;
import com.liferay.change.tracking.service.CTCollectionLocalService;
import com.liferay.change.tracking.service.CTEntryLocalService;
import com.liferay.change.tracking.service.CTSchemaVersionLocalService;
import com.liferay.petra.sql.dsl.DSLQueryFactoryUtil;
import com.liferay.petra.string.StringBundler;
import com.liferay.portal.kernel.exception.PortalException;
import com.liferay.portal.kernel.model.ClassName;
import com.liferay.portal.kernel.service.ClassNameLocalService;
import com.liferay.portal.kernel.util.ListUtil;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

/**
 * @author David Truong
 */
@Component(service = PublishValidator.class)
public class PublishValidatorImpl implements PublishValidator {

	@Override
	public List<PublishBlocker> getPublishBlockers(
			CTCollection ctCollection, boolean checkConflicts)
		throws PortalException {

		List<PublishBlocker> publishBlockers = new ArrayList<>();

		if (!_ctSchemaVersionLocalService.isLatestCTSchemaVersion(
				ctCollection.getSchemaVersionId())) {

			publishBlockers.add(
				new PublishBlocker(
					"unable-to-publish-x-because-it-is-out-of-date-with-the-" +
						"current-release",
					StringBundler.concat(
						"Unable to publish ", ctCollection.getName(),
						" because it is out of date with the current release"),
					"reactivate-the-publication-to-update-it-to-the-current-" +
						"release,-or-move-its-changes-to-another-publication",
					PublishBlocker.TYPE_OUT_OF_DATE, ctCollection.getName()));
		}

		if (ctCollection.isEmpty()) {
			publishBlockers.add(
				new PublishBlocker(
					"unable-to-publish-x-because-it-has-no-changes",
					StringBundler.concat(
						"Unable to publish ", ctCollection.getName(),
						" because it has no changes"),
					"add-changes-to-the-publication-before-publishing-it",
					PublishBlocker.TYPE_EMPTY, ctCollection.getName()));

			return publishBlockers;
		}

		Set<Long> missingModelClassNameIds = new HashSet<>();

		for (long modelClassNameId :
				_ctEntryLocalService.<List<Long>>dslQuery(
					DSLQueryFactoryUtil.selectDistinct(
						CTEntryTable.INSTANCE.modelClassNameId
					).from(
						CTEntryTable.INSTANCE
					).where(
						CTEntryTable.INSTANCE.ctCollectionId.eq(
							ctCollection.getCtCollectionId())
					).orderBy(
						CTEntryTable.INSTANCE.modelClassNameId.ascending()
					))) {

			if (_ctServiceRegistry.getCTService(modelClassNameId) != null) {
				continue;
			}

			missingModelClassNameIds.add(modelClassNameId);

			publishBlockers.add(
				new PublishBlocker(
					"unable-to-publish-x-because-the-service-for-x-is-missing",
					StringBundler.concat(
						"Unable to publish ", ctCollection.getName(),
						" because service for ", modelClassNameId,
						" is missing"),
					"deploy-and-start-the-module-that-provides-this-type-of-" +
						"change,-then-try-again",
					PublishBlocker.TYPE_MISSING_SERVICE, ctCollection.getName(),
					_getModelClassName(modelClassNameId)));
		}

		if (!checkConflicts) {
			return publishBlockers;
		}

		List<CTEntry> ctEntries = ListUtil.filter(
			_ctEntryLocalService.getCTCollectionCTEntries(
				ctCollection.getCtCollectionId()),
			ctEntry -> !missingModelClassNameIds.contains(
				ctEntry.getModelClassNameId()));

		Map<Long, List<ConflictInfo>> conflictInfosMap =
			_ctCollectionLocalService.checkConflicts(
				ctCollection.getCompanyId(), ctEntries,
				ctCollection.getCtCollectionId(), ctCollection.getName(),
				CTConstants.CT_COLLECTION_ID_PRODUCTION, "Production");

		List<ConflictInfo> unresolvedConflictInfos = new ArrayList<>();

		for (List<ConflictInfo> conflictInfos : conflictInfosMap.values()) {
			for (ConflictInfo conflictInfo : conflictInfos) {
				if (!conflictInfo.isResolved()) {
					unresolvedConflictInfos.add(conflictInfo);
				}
			}
		}

		if (!unresolvedConflictInfos.isEmpty()) {
			publishBlockers.add(
				new PublishBlocker(
					"unable-to-publish-x-because-it-has-unresolved-conflicts",
					StringBundler.concat(
						"Unable to publish ", ctCollection.getName(),
						" because of unresolved conflicts: ",
						unresolvedConflictInfos),
					"resolve-or-discard-the-conflicting-changes,-then-try-" +
						"again",
					PublishBlocker.TYPE_UNRESOLVED_CONFLICTS,
					ctCollection.getName()));
		}

		return publishBlockers;
	}

	@Override
	public void validate(CTCollection ctCollection) throws PortalException {
		List<PublishBlocker> publishBlockers = getPublishBlockers(
			ctCollection, true);

		if (!publishBlockers.isEmpty()) {
			throw new CTPublishBlockedException(publishBlockers);
		}
	}

	private String _getModelClassName(long modelClassNameId) {
		ClassName className = _classNameLocalService.fetchClassName(
			modelClassNameId);

		if (className == null) {
			return String.valueOf(modelClassNameId);
		}

		return className.getValue();
	}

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

}