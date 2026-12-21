/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.change.tracking.publish.preview;

import java.util.List;
import java.util.Set;

/**
 * @author David Truong
 */
public class CTPublishPreview {

	public CTPublishPreview(
		List<CTPublishPreviewChangeCount> ctPublishPreviewChangeCounts,
		List<CTPublishPreviewConflict> ctPublishPreviewConflicts,
		List<CTPublishPreviewFriendlyURLChange>
			ctPublishPreviewFriendlyURLChanges,
		boolean latestCTSchemaVersion, Set<Long> plids) {

		_ctPublishPreviewChangeCounts = ctPublishPreviewChangeCounts;
		_ctPublishPreviewConflicts = ctPublishPreviewConflicts;
		_ctPublishPreviewFriendlyURLChanges =
			ctPublishPreviewFriendlyURLChanges;
		_latestCTSchemaVersion = latestCTSchemaVersion;
		_plids = plids;
	}

	public List<CTPublishPreviewChangeCount> getCTPublishPreviewChangeCounts() {
		return _ctPublishPreviewChangeCounts;
	}

	public List<CTPublishPreviewConflict> getCTPublishPreviewConflicts() {
		return _ctPublishPreviewConflicts;
	}

	public List<CTPublishPreviewFriendlyURLChange>
		getCTPublishPreviewFriendlyURLChanges() {

		return _ctPublishPreviewFriendlyURLChanges;
	}

	public Set<Long> getPlids() {
		return _plids;
	}

	public boolean hasUnresolvedConflicts() {
		for (CTPublishPreviewConflict ctPublishPreviewConflict :
				_ctPublishPreviewConflicts) {

			if (!ctPublishPreviewConflict.isResolved()) {
				return true;
			}
		}

		return false;
	}

	public boolean isLatestCTSchemaVersion() {
		return _latestCTSchemaVersion;
	}

	private final List<CTPublishPreviewChangeCount>
		_ctPublishPreviewChangeCounts;
	private final List<CTPublishPreviewConflict> _ctPublishPreviewConflicts;
	private final List<CTPublishPreviewFriendlyURLChange>
		_ctPublishPreviewFriendlyURLChanges;
	private final boolean _latestCTSchemaVersion;
	private final Set<Long> _plids;

}
