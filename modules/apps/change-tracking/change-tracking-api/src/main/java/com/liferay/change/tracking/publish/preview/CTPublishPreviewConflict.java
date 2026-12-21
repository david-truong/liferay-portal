/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.change.tracking.publish.preview;

/**
 * @author David Truong
 */
public class CTPublishPreviewConflict {

	public CTPublishPreviewConflict(
		String conflictDescription, long modelClassNameId,
		String resolutionDescription, boolean resolved, long sourcePrimaryKey,
		long targetPrimaryKey) {

		_conflictDescription = conflictDescription;
		_modelClassNameId = modelClassNameId;
		_resolutionDescription = resolutionDescription;
		_resolved = resolved;
		_sourcePrimaryKey = sourcePrimaryKey;
		_targetPrimaryKey = targetPrimaryKey;
	}

	public String getConflictDescription() {
		return _conflictDescription;
	}

	public long getModelClassNameId() {
		return _modelClassNameId;
	}

	public String getResolutionDescription() {
		return _resolutionDescription;
	}

	public long getSourcePrimaryKey() {
		return _sourcePrimaryKey;
	}

	public long getTargetPrimaryKey() {
		return _targetPrimaryKey;
	}

	public boolean isResolved() {
		return _resolved;
	}

	private final String _conflictDescription;
	private final long _modelClassNameId;
	private final String _resolutionDescription;
	private final boolean _resolved;
	private final long _sourcePrimaryKey;
	private final long _targetPrimaryKey;

}
