/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.change.tracking.publish.preview;

/**
 * @author David Truong
 */
public class CTPublishPreviewChangeCount {

	public CTPublishPreviewChangeCount(
		int additionCount, int deletionCount, long groupId,
		long modelClassNameId, int modificationCount) {

		_additionCount = additionCount;
		_deletionCount = deletionCount;
		_groupId = groupId;
		_modelClassNameId = modelClassNameId;
		_modificationCount = modificationCount;
	}

	public int getAdditionCount() {
		return _additionCount;
	}

	public int getDeletionCount() {
		return _deletionCount;
	}

	public long getGroupId() {
		return _groupId;
	}

	public long getModelClassNameId() {
		return _modelClassNameId;
	}

	public int getModificationCount() {
		return _modificationCount;
	}

	private final int _additionCount;
	private final int _deletionCount;
	private final long _groupId;
	private final long _modelClassNameId;
	private final int _modificationCount;

}
