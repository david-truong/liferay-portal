/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.change.tracking.review;

/**
 * @author David Truong
 */
public class CTReviewConstants {

	public static final int TYPE_APPROVED = 1;

	public static final int TYPE_CHANGES_REQUESTED = 2;

	public static final String TYPE_LABEL_APPROVED = "approved";

	public static final String TYPE_LABEL_CHANGES_REQUESTED =
		"changes-requested";

	public static String getTypeLabel(int type) {
		if (type == TYPE_APPROVED) {
			return TYPE_LABEL_APPROVED;
		}

		return TYPE_LABEL_CHANGES_REQUESTED;
	}

	public static boolean isValidType(int type) {
		if ((type == TYPE_APPROVED) || (type == TYPE_CHANGES_REQUESTED)) {
			return true;
		}

		return false;
	}

}