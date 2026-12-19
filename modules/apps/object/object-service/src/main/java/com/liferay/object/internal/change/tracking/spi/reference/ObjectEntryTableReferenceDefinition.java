/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.object.internal.change.tracking.spi.reference;

import com.liferay.change.tracking.spi.reference.TableReferenceDefinition;
import com.liferay.change.tracking.spi.reference.builder.ChildTableReferenceInfoBuilder;
import com.liferay.change.tracking.spi.reference.builder.ParentTableReferenceInfoBuilder;
import com.liferay.object.model.ObjectEntryTable;
import com.liferay.object.service.persistence.ObjectEntryPersistence;
import com.liferay.portal.kernel.service.persistence.BasePersistence;

import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

/**
 * @author David Truong
 */
@Component(service = TableReferenceDefinition.class)
public class ObjectEntryTableReferenceDefinition
	implements TableReferenceDefinition<ObjectEntryTable> {

	@Override
	public void defineChildTableReferences(
		ChildTableReferenceInfoBuilder<ObjectEntryTable>
			childTableReferenceInfoBuilder) {
	}

	@Override
	public void defineParentTableReferences(
		ParentTableReferenceInfoBuilder<ObjectEntryTable>
			parentTableReferenceInfoBuilder) {

		parentTableReferenceInfoBuilder.groupedModel(
			ObjectEntryTable.INSTANCE
		).referenceInnerJoin(
			fromStep -> {
				ObjectEntryTable aliasObjectEntryTable =
					ObjectEntryTable.INSTANCE.as("aliasObjectEntryTable");

				return fromStep.from(
					aliasObjectEntryTable
				).innerJoinON(
					ObjectEntryTable.INSTANCE,
					ObjectEntryTable.INSTANCE.headObjectEntryId.eq(
						aliasObjectEntryTable.objectEntryId
					).and(
						ObjectEntryTable.INSTANCE.objectEntryId.neq(
							ObjectEntryTable.INSTANCE.headObjectEntryId)
					)
				);
			}
		);
	}

	@Override
	public BasePersistence<?> getBasePersistence() {
		return _objectEntryPersistence;
	}

	@Override
	public ObjectEntryTable getTable() {
		return ObjectEntryTable.INSTANCE;
	}

	@Reference
	private ObjectEntryPersistence _objectEntryPersistence;

}
