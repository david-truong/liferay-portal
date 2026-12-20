/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.change.tracking.publish.preview;

/**
 * @author David Truong
 */
public class CTPublishPreviewFriendlyURLChange {

	public CTPublishPreviewFriendlyURLChange(
		boolean automaticallyResolved, long groupId, String languageId,
		long plid, boolean privateLayout, String productionFriendlyURL,
		String publicationFriendlyURL) {

		_automaticallyResolved = automaticallyResolved;
		_groupId = groupId;
		_languageId = languageId;
		_plid = plid;
		_privateLayout = privateLayout;
		_productionFriendlyURL = productionFriendlyURL;
		_publicationFriendlyURL = publicationFriendlyURL;
	}

	public long getGroupId() {
		return _groupId;
	}

	public String getLanguageId() {
		return _languageId;
	}

	public long getPlid() {
		return _plid;
	}

	public String getProductionFriendlyURL() {
		return _productionFriendlyURL;
	}

	public String getPublicationFriendlyURL() {
		return _publicationFriendlyURL;
	}

	public boolean isAutomaticallyResolved() {
		return _automaticallyResolved;
	}

	public boolean isPrivateLayout() {
		return _privateLayout;
	}

	private final boolean _automaticallyResolved;
	private final long _groupId;
	private final String _languageId;
	private final long _plid;
	private final boolean _privateLayout;
	private final String _productionFriendlyURL;
	private final String _publicationFriendlyURL;

}
