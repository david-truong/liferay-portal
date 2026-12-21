/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.change.tracking.web.internal.helper;

import com.liferay.change.tracking.model.CTCollection;
import com.liferay.change.tracking.model.CTCollectionTable;
import com.liferay.change.tracking.model.CTEntry;
import com.liferay.change.tracking.model.CTEntryTable;
import com.liferay.change.tracking.service.CTEntryLocalService;
import com.liferay.petra.sql.dsl.DSLQueryFactoryUtil;
import com.liferay.portal.kernel.workflow.WorkflowConstants;

import java.util.List;

import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

/**
 * @author David Truong
 */
@Component(service = PublicationRevertHelper.class)
public class PublicationRevertHelper {

	public List<CTEntry> getLaterPublishedCTEntries(CTCollection ctCollection) {
		CTEntryTable revertedCTEntryTable = CTEntryTable.INSTANCE.as(
			"revertedCTEntryTable");

		return _ctEntryLocalService.dslQuery(
			DSLQueryFactoryUtil.select(
				CTEntryTable.INSTANCE
			).from(
				CTEntryTable.INSTANCE
			).innerJoinON(
				CTCollectionTable.INSTANCE,
				CTCollectionTable.INSTANCE.ctCollectionId.eq(
					CTEntryTable.INSTANCE.ctCollectionId
				).and(
					CTCollectionTable.INSTANCE.status.eq(
						WorkflowConstants.STATUS_APPROVED)
				).and(
					CTCollectionTable.INSTANCE.statusDate.gt(
						ctCollection.getStatusDate())
				)
			).innerJoinON(
				revertedCTEntryTable,
				revertedCTEntryTable.modelClassNameId.eq(
					CTEntryTable.INSTANCE.modelClassNameId
				).and(
					revertedCTEntryTable.modelClassPK.eq(
						CTEntryTable.INSTANCE.modelClassPK)
				)
			).where(
				CTEntryTable.INSTANCE.companyId.eq(
					ctCollection.getCompanyId()
				).and(
					revertedCTEntryTable.ctCollectionId.eq(
						ctCollection.getCtCollectionId())
				)
			).orderBy(
				CTCollectionTable.INSTANCE.statusDate.ascending()
			));
	}

	@Reference
	private CTEntryLocalService _ctEntryLocalService;

}