/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.change.tracking.publish.preview;

import com.liferay.portal.kernel.exception.PortalException;

import java.util.Locale;

import org.osgi.annotation.versioning.ProviderType;

/**
 * @author David Truong
 */
@ProviderType
public interface CTPublishPreviewHelper {

	public CTPublishPreview getCTPublishPreview(
			long ctCollectionId, Locale locale)
		throws PortalException;

}
