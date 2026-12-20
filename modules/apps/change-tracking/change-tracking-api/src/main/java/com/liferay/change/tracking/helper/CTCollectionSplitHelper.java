/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2025-06
 */

package com.liferay.change.tracking.helper;

import com.liferay.change.tracking.model.CTCollection;
import com.liferay.change.tracking.model.CTEntry;
import com.liferay.portal.kernel.exception.PortalException;
import com.liferay.portal.kernel.json.JSONArray;

import java.util.List;

/**
 * @author David Truong
 */
public interface CTCollectionSplitHelper {

	public long addSplitCTCollectionBackgroundTask(
			long userId, long ctCollectionId, boolean copyCollaborators,
			JSONArray groupsJSONArray)
		throws PortalException;

	public List<List<CTEntry>> getComponentCTEntries(long ctCollectionId)
		throws PortalException;

	public boolean isSplitRecommended(long ctCollectionId)
		throws PortalException;

	public void mergeCTCollection(
			long fromCTCollectionId, long toCTCollectionId,
			boolean deleteFromCTCollection)
		throws PortalException;

	public CTCollection moveCTEntries(
			long userId, long fromCTCollectionId, String name,
			String description, boolean copyCollaborators, long[] ctEntryIds)
		throws PortalException;

	public JSONArray splitCTCollection(
			long userId, long ctCollectionId, boolean copyCollaborators,
			JSONArray groupsJSONArray)
		throws PortalException;

}