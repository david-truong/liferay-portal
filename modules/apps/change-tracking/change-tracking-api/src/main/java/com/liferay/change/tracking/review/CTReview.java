/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.change.tracking.review;

import java.util.Date;

/**
 * @author David Truong
 */
public class CTReview {

	public CTReview(
		String comment, Date createDate, boolean outdated, int type,
		long userId) {

		_comment = comment;
		_createDate = createDate;
		_outdated = outdated;
		_type = type;
		_userId = userId;
	}

	public String getComment() {
		return _comment;
	}

	public Date getCreateDate() {
		return _createDate;
	}

	public int getType() {
		return _type;
	}

	public long getUserId() {
		return _userId;
	}

	public boolean isApproved() {
		if (_type == CTReviewConstants.TYPE_APPROVED) {
			return true;
		}

		return false;
	}

	public boolean isOutdated() {
		return _outdated;
	}

	private final String _comment;
	private final Date _createDate;
	private final boolean _outdated;
	private final int _type;
	private final long _userId;

}