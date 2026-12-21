/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.change.tracking.review;

import com.liferay.portal.kernel.exception.PortalException;
import com.liferay.portal.kernel.security.permission.PermissionChecker;

import java.util.List;

import org.osgi.annotation.versioning.ProviderType;

/**
 * @author David Truong
 */
@ProviderType
public interface CTReviewManager {

	public CTReview addCTReview(long ctCollectionId, int type, String comment)
		throws PortalException;

	public void checkPublish(long ctCollectionId, long userId)
		throws PortalException;

	public int getApprovalsCount(long ctCollectionId) throws PortalException;

	public CTReviewRules getCompanyCTReviewRules(long companyId)
		throws PortalException;

	public CTReviewRules getCTCollectionCTReviewRules(long ctCollectionId);

	public CTReviewRules getCTCollectionTemplateCTReviewRules(
		long ctCollectionTemplateId);

	public long getCTCollectionTemplateId(long ctCollectionId);

	public List<CTReview> getCTReviews(long ctCollectionId);

	public CTReviewRules getEffectiveCTReviewRules(long ctCollectionId)
		throws PortalException;

	public CTReviewRules getInheritedCTReviewRules(long ctCollectionId)
		throws PortalException;

	public boolean hasChangesRequested(long ctCollectionId);

	public boolean isAuthor(long ctCollectionId, long userId);

	public boolean isReviewer(
			long ctCollectionId, PermissionChecker permissionChecker)
		throws PortalException;

	public void updateCTCollectionTemplateId(
			long ctCollectionId, long ctCollectionTemplateId)
		throws PortalException;

	public void updateCTReviewRules(
			long ctCollectionId, CTReviewRules ctReviewRules)
		throws PortalException;

}