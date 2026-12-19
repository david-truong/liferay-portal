/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.object.internal.change.tracking;

import com.liferay.object.model.ObjectDefinition;
import com.liferay.object.model.ObjectEntry;
import com.liferay.petra.lang.SafeCloseable;
import com.liferay.portal.kernel.change.tracking.CTCollectionThreadLocal;

/**
 * @author David Truong
 */
public class ObjectEntryCTUtil {

	public static boolean isCTEnabled(ObjectDefinition objectDefinition) {
		if (objectDefinition.isDefaultStorageType() &&
			objectDefinition.isEnableObjectEntryVersioning() &&
			!objectDefinition.isRootDescendantNode() &&
			!objectDefinition.isUnmodifiableSystemObject()) {

			return true;
		}

		return false;
	}

	public static boolean isProductionObjectEntryInCTCollection(
		ObjectDefinition objectDefinition, ObjectEntry objectEntry) {

		if (!CTCollectionThreadLocal.isProductionMode() &&
			isCTEnabled(objectDefinition) &&
			(objectEntry.getCtCollectionId() ==
				CTCollectionThreadLocal.CT_COLLECTION_ID_PRODUCTION)) {

			return true;
		}

		return false;
	}

	public static SafeCloseable setProductionModeWithSafeCloseable(
		ObjectDefinition objectDefinition) {

		if (CTCollectionThreadLocal.isProductionMode() ||
			isCTEnabled(objectDefinition)) {

			return CTCollectionThreadLocal.setCTCollectionIdWithSafeCloseable(
				CTCollectionThreadLocal.getCTCollectionId());
		}

		return CTCollectionThreadLocal.setProductionModeWithSafeCloseable();
	}

}