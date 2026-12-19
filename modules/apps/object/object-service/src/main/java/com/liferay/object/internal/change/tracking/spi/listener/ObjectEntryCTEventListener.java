/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.object.internal.change.tracking.spi.listener;

import com.liferay.change.tracking.constants.CTConstants;
import com.liferay.change.tracking.model.CTEntry;
import com.liferay.change.tracking.service.CTEntryLocalService;
import com.liferay.change.tracking.spi.exception.CTEventException;
import com.liferay.change.tracking.spi.listener.CTEventListener;
import com.liferay.object.internal.change.tracking.ObjectEntryCTUtil;
import com.liferay.object.model.ObjectDefinition;
import com.liferay.object.model.ObjectEntry;
import com.liferay.object.model.ObjectEntryVersion;
import com.liferay.object.service.ObjectDefinitionLocalService;
import com.liferay.object.service.ObjectEntryLocalService;
import com.liferay.object.service.ObjectEntryVersionLocalService;
import com.liferay.petra.lang.SafeCloseable;
import com.liferay.portal.kernel.change.tracking.CTCollectionThreadLocal;
import com.liferay.portal.kernel.exception.PortalException;
import com.liferay.portal.kernel.search.Indexer;
import com.liferay.portal.kernel.search.IndexerRegistryUtil;
import com.liferay.portal.kernel.service.ServiceContext;
import com.liferay.portal.kernel.util.Portal;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

/**
 * Applies the object entry changes of a publication that are kept outside the
 * ObjectEntry table: values edited in a publication are stored in draft rows
 * that are published onto their head entries, and the values of entries
 * deleted in a publication are removed once the publication is published.
 *
 * @author David Truong
 */
@Component(service = CTEventListener.class)
public class ObjectEntryCTEventListener implements CTEventListener {

	@Override
	public void onAfterPublish(long ctCollectionId) throws CTEventException {
		List<ObjectEntry> deletedObjectEntries =
			_deletedObjectEntriesMap.remove(ctCollectionId);

		try (SafeCloseable safeCloseable =
				CTCollectionThreadLocal.setProductionModeWithSafeCloseable()) {

			for (CTEntry ctEntry :
					_getCTEntries(
						ctCollectionId, CTConstants.CT_CHANGE_TYPE_ADDITION)) {

				ObjectEntry objectEntry =
					_objectEntryLocalService.fetchObjectEntry(
						ctEntry.getModelClassPK());

				if (objectEntry == null) {
					continue;
				}

				if (objectEntry.isTypeDraft()) {
					_publishDraftObjectEntry(objectEntry);
				}
				else if (objectEntry.isHead()) {
					_addObjectEntryVersion(objectEntry);
				}
			}

			if (deletedObjectEntries == null) {
				return;
			}

			for (ObjectEntry objectEntry : deletedObjectEntries) {
				_objectEntryLocalService.deleteObjectEntry(objectEntry);
			}
		}
		catch (PortalException portalException) {
			throw new CTEventException(portalException);
		}
	}

	@Override
	public void onBeforePublish(long ctCollectionId) {
		List<ObjectEntry> deletedObjectEntries = new ArrayList<>();

		try (SafeCloseable safeCloseable =
				CTCollectionThreadLocal.setProductionModeWithSafeCloseable()) {

			for (CTEntry ctEntry :
					_getCTEntries(
						ctCollectionId, CTConstants.CT_CHANGE_TYPE_DELETION)) {

				ObjectEntry objectEntry =
					_objectEntryLocalService.fetchObjectEntry(
						ctEntry.getModelClassPK());

				if (objectEntry != null) {
					deletedObjectEntries.add(objectEntry);
				}
			}
		}

		if (deletedObjectEntries.isEmpty()) {
			_deletedObjectEntriesMap.remove(ctCollectionId);
		}
		else {
			_deletedObjectEntriesMap.put(ctCollectionId, deletedObjectEntries);
		}
	}

	private void _addObjectEntryVersion(ObjectEntry objectEntry)
		throws PortalException {

		ObjectDefinition objectDefinition =
			_objectDefinitionLocalService.getObjectDefinition(
				objectEntry.getObjectDefinitionId());

		if (!ObjectEntryCTUtil.isCTEnabled(objectDefinition)) {
			return;
		}

		ObjectEntryVersion objectEntryVersion =
			_objectEntryVersionLocalService.addObjectEntryVersion(
				objectEntry.getUserId(), objectEntry);

		objectEntry.setVersion(objectEntryVersion.getVersion());

		objectEntry = _objectEntryLocalService.updateObjectEntry(objectEntry);

		if (!objectDefinition.isActive() ||
			!objectDefinition.isEnableIndexSearch()) {

			return;
		}

		Indexer<ObjectEntry> indexer = IndexerRegistryUtil.getIndexer(
			objectDefinition.getClassName());

		if (indexer != null) {
			indexer.reindex(objectEntry);
		}
	}

	private List<CTEntry> _getCTEntries(long ctCollectionId, int changeType) {
		List<CTEntry> ctEntries = new ArrayList<>();

		for (CTEntry ctEntry :
				_ctEntryLocalService.getCTEntries(
					ctCollectionId,
					_portal.getClassNameId(ObjectEntry.class.getName()))) {

			if (ctEntry.getChangeType() == changeType) {
				ctEntries.add(ctEntry);
			}
		}

		return ctEntries;
	}

	private void _publishDraftObjectEntry(ObjectEntry draftObjectEntry)
		throws PortalException {

		ServiceContext serviceContext = new ServiceContext();

		serviceContext.setCompanyId(draftObjectEntry.getCompanyId());
		serviceContext.setScopeGroupId(draftObjectEntry.getGroupId());
		serviceContext.setUserId(draftObjectEntry.getUserId());

		_objectEntryLocalService.publishDraftObjectEntry(
			draftObjectEntry.getUserId(), draftObjectEntry.getObjectEntryId(),
			serviceContext);
	}

	@Reference
	private CTEntryLocalService _ctEntryLocalService;

	private final Map<Long, List<ObjectEntry>> _deletedObjectEntriesMap =
		new ConcurrentHashMap<>();

	@Reference
	private ObjectDefinitionLocalService _objectDefinitionLocalService;

	@Reference
	private ObjectEntryLocalService _objectEntryLocalService;

	@Reference
	private ObjectEntryVersionLocalService _objectEntryVersionLocalService;

	@Reference
	private Portal _portal;

}