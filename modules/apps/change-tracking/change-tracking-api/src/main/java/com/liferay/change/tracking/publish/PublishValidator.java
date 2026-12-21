/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.change.tracking.publish;

import com.liferay.change.tracking.model.CTCollection;
import com.liferay.portal.kernel.exception.PortalException;

import java.util.List;

/**
 * @author David Truong
 */
public interface PublishValidator {

	public List<PublishBlocker> getPublishBlockers(
			CTCollection ctCollection, boolean checkConflicts)
		throws PortalException;

	public void validate(CTCollection ctCollection) throws PortalException;

}