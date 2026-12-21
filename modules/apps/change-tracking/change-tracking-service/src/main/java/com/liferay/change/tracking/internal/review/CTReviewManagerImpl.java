/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.change.tracking.internal.review;

import com.liferay.change.tracking.configuration.CTSettingsConfiguration;
import com.liferay.change.tracking.constants.CTActionKeys;
import com.liferay.change.tracking.constants.CTRoleConstants;
import com.liferay.change.tracking.constants.PublicationRoleConstants;
import com.liferay.change.tracking.exception.CTLocalizedException;
import com.liferay.change.tracking.mapping.CTMappingTableInfo;
import com.liferay.change.tracking.model.CTCollection;
import com.liferay.change.tracking.model.CTCollectionTemplate;
import com.liferay.change.tracking.model.CTEntryTable;
import com.liferay.change.tracking.review.CTReview;
import com.liferay.change.tracking.review.CTReviewConstants;
import com.liferay.change.tracking.review.CTReviewManager;
import com.liferay.change.tracking.review.CTReviewRules;
import com.liferay.change.tracking.service.CTCollectionLocalService;
import com.liferay.change.tracking.service.CTCollectionTemplateLocalService;
import com.liferay.change.tracking.service.CTEntryLocalService;
import com.liferay.json.storage.service.JSONStorageEntryLocalService;
import com.liferay.petra.lang.SafeCloseable;
import com.liferay.petra.sql.dsl.DSLFunctionFactoryUtil;
import com.liferay.petra.sql.dsl.DSLQueryFactoryUtil;
import com.liferay.petra.string.StringBundler;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.configuration.module.configuration.ConfigurationProvider;
import com.liferay.portal.kernel.change.tracking.CTCollectionThreadLocal;
import com.liferay.portal.kernel.exception.PortalException;
import com.liferay.portal.kernel.json.JSONArray;
import com.liferay.portal.kernel.json.JSONFactory;
import com.liferay.portal.kernel.json.JSONObject;
import com.liferay.portal.kernel.json.JSONUtil;
import com.liferay.portal.kernel.model.Group;
import com.liferay.portal.kernel.model.User;
import com.liferay.portal.kernel.security.auth.PrincipalException;
import com.liferay.portal.kernel.security.permission.ActionKeys;
import com.liferay.portal.kernel.security.permission.PermissionChecker;
import com.liferay.portal.kernel.security.permission.PermissionThreadLocal;
import com.liferay.portal.kernel.security.permission.resource.ModelResourcePermission;
import com.liferay.portal.kernel.service.ClassNameLocalService;
import com.liferay.portal.kernel.service.GroupLocalService;
import com.liferay.portal.kernel.service.UserGroupRoleLocalService;
import com.liferay.portal.kernel.util.GetterUtil;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

/**
 * @author David Truong
 */
@Component(service = CTReviewManager.class)
public class CTReviewManagerImpl implements CTReviewManager {

	@Override
	public CTReview addCTReview(long ctCollectionId, int type, String comment)
		throws PortalException {

		if (!CTReviewConstants.isValidType(type)) {
			throw new IllegalArgumentException("Invalid review type " + type);
		}

		CTCollection ctCollection = _ctCollectionLocalService.getCTCollection(
			ctCollectionId);

		if (!ctCollection.isInProgress()) {
			throw new CTLocalizedException(
				StringBundler.concat(
					"Unable to review ", ctCollection.getName(),
					" because it is not in progress"),
				"publications-can-only-be-reviewed-while-they-are-in-progress");
		}

		PermissionChecker permissionChecker =
			PermissionThreadLocal.getPermissionChecker();

		if (!isReviewer(ctCollectionId, permissionChecker)) {
			throw new PrincipalException(
				StringBundler.concat(
					"User ", permissionChecker.getUserId(),
					" is not a reviewer of publication ", ctCollectionId));
		}

		CTReviewRules ctReviewRules = getEffectiveCTReviewRules(
			ctCollectionId);

		if ((type == CTReviewConstants.TYPE_APPROVED) &&
			!ctReviewRules.isAuthorApprovalAllowed() &&
			isAuthor(ctCollectionId, permissionChecker.getUserId())) {

			throw new CTLocalizedException(
				StringBundler.concat(
					"User ", permissionChecker.getUserId(),
					" cannot approve publication ", ctCollectionId,
					" because the user authored changes in it"),
				"you-cannot-approve-a-publication-that-contains-your-own-" +
					"changes");
		}

		Date createDate = new Date();

		JSONObject jsonObject = _getJSONObject(ctCollectionId);

		JSONArray reviewsJSONArray = jsonObject.getJSONArray("reviews");

		if (reviewsJSONArray == null) {
			reviewsJSONArray = _jsonFactory.createJSONArray();
		}

		reviewsJSONArray.put(
			JSONUtil.put(
				"changesFingerprint", _getChangesFingerprint(ctCollectionId)
			).put(
				"comment", GetterUtil.getString(comment)
			).put(
				"createDate", createDate.getTime()
			).put(
				"type", type
			).put(
				"userId", permissionChecker.getUserId()
			));

		jsonObject.put("reviews", reviewsJSONArray);

		_updateJSONObject(
			ctCollection.getCompanyId(), ctCollectionId, jsonObject);

		return new CTReview(
			GetterUtil.getString(comment), createDate, false, type,
			permissionChecker.getUserId());
	}

	@Override
	public void checkPublish(long ctCollectionId, long userId)
		throws PortalException {

		CTReviewRules ctReviewRules = getEffectiveCTReviewRules(
			ctCollectionId);

		if (!ctReviewRules.isAuthorPublishAllowed() &&
			isAuthor(ctCollectionId, userId)) {

			throw new CTLocalizedException(
				StringBundler.concat(
					"User ", userId, " cannot publish publication ",
					ctCollectionId, " because the user authored changes in it"),
				"you-cannot-publish-a-publication-that-contains-your-own-" +
					"changes");
		}

		int requiredApprovalsCount = GetterUtil.getInteger(
			ctReviewRules.getRequiredApprovalsCount());

		if (requiredApprovalsCount <= 0) {
			return;
		}

		List<CTReview> ctReviews = _getLatestCTReviews(ctCollectionId);

		for (CTReview ctReview : ctReviews) {
			if (!ctReview.isApproved()) {
				throw new CTLocalizedException(
					StringBundler.concat(
						"Unable to publish publication ", ctCollectionId,
						" because user ", ctReview.getUserId(),
						" requested changes"),
					"a-reviewer-requested-changes-to-this-publication.-" +
						"modify-the-publication-to-address-them-before-" +
							"publishing");
			}
		}

		int approvalsCount = _getApprovalsCount(
			ctCollectionId, ctReviewRules, ctReviews);

		if (approvalsCount < requiredApprovalsCount) {
			throw new CTLocalizedException(
				StringBundler.concat(
					"Unable to publish publication ", ctCollectionId,
					" because it has ", approvalsCount, " of ",
					requiredApprovalsCount, " required approvals"),
				"this-publication-requires-x-approvals-before-it-can-be-" +
					"published,-but-it-has-x",
				requiredApprovalsCount, approvalsCount);
		}
	}

	@Override
	public int getApprovalsCount(long ctCollectionId) throws PortalException {
		return _getApprovalsCount(
			ctCollectionId, getEffectiveCTReviewRules(ctCollectionId),
			_getLatestCTReviews(ctCollectionId));
	}

	@Override
	public CTReviewRules getCompanyCTReviewRules(long companyId)
		throws PortalException {

		CTSettingsConfiguration ctSettingsConfiguration =
			_configurationProvider.getCompanyConfiguration(
				CTSettingsConfiguration.class, companyId);

		return new CTReviewRules(
			ctSettingsConfiguration.authorApprovalAllowed(),
			ctSettingsConfiguration.authorPublishAllowed(),
			Math.max(0, ctSettingsConfiguration.requiredApprovalsCount()));
	}

	@Override
	public CTReviewRules getCTCollectionCTReviewRules(long ctCollectionId) {
		JSONObject jsonObject = _getJSONObject(ctCollectionId);

		return CTReviewRules.fromJSONObject(
			jsonObject.getJSONObject("reviewRules"));
	}

	@Override
	public CTReviewRules getCTCollectionTemplateCTReviewRules(
		long ctCollectionTemplateId) {

		CTCollectionTemplate ctCollectionTemplate =
			_ctCollectionTemplateLocalService.fetchCTCollectionTemplate(
				ctCollectionTemplateId);

		if (ctCollectionTemplate == null) {
			return new CTReviewRules(null, null, null);
		}

		JSONObject jsonObject = ctCollectionTemplate.getJSONObject();

		if (jsonObject == null) {
			return new CTReviewRules(null, null, null);
		}

		return CTReviewRules.fromJSONObject(
			jsonObject.getJSONObject("reviewRules"));
	}

	@Override
	public long getCTCollectionTemplateId(long ctCollectionId) {
		JSONObject jsonObject = _getJSONObject(ctCollectionId);

		return jsonObject.getLong("ctCollectionTemplateId");
	}

	@Override
	public List<CTReview> getCTReviews(long ctCollectionId) {
		String changesFingerprint = _getChangesFingerprint(ctCollectionId);

		JSONObject jsonObject = _getJSONObject(ctCollectionId);

		JSONArray reviewsJSONArray = jsonObject.getJSONArray("reviews");

		if (reviewsJSONArray == null) {
			return new ArrayList<>();
		}

		List<CTReview> ctReviews = new ArrayList<>();

		for (int i = reviewsJSONArray.length() - 1; i >= 0; i--) {
			JSONObject reviewJSONObject = reviewsJSONArray.getJSONObject(i);

			ctReviews.add(
				new CTReview(
					reviewJSONObject.getString("comment"),
					new Date(reviewJSONObject.getLong("createDate")),
					!Objects.equals(
						changesFingerprint,
						reviewJSONObject.getString("changesFingerprint")),
					reviewJSONObject.getInt("type"),
					reviewJSONObject.getLong("userId")));
		}

		return ctReviews;
	}

	@Override
	public CTReviewRules getEffectiveCTReviewRules(long ctCollectionId)
		throws PortalException {

		CTReviewRules ctReviewRules = getCTCollectionCTReviewRules(
			ctCollectionId);

		return ctReviewRules.merge(getInheritedCTReviewRules(ctCollectionId));
	}

	@Override
	public CTReviewRules getInheritedCTReviewRules(long ctCollectionId)
		throws PortalException {

		CTCollection ctCollection = _ctCollectionLocalService.getCTCollection(
			ctCollectionId);

		CTReviewRules ctReviewRules = getCTCollectionTemplateCTReviewRules(
			getCTCollectionTemplateId(ctCollectionId));

		return ctReviewRules.merge(
			getCompanyCTReviewRules(ctCollection.getCompanyId()));
	}

	@Override
	public boolean hasChangesRequested(long ctCollectionId) {
		for (CTReview ctReview : _getLatestCTReviews(ctCollectionId)) {
			if (!ctReview.isApproved()) {
				return true;
			}
		}

		return false;
	}

	@Override
	public boolean isAuthor(long ctCollectionId, long userId) {
		int count = _ctEntryLocalService.dslQueryCount(
			DSLQueryFactoryUtil.count(
			).from(
				CTEntryTable.INSTANCE
			).where(
				CTEntryTable.INSTANCE.ctCollectionId.eq(
					ctCollectionId
				).and(
					CTEntryTable.INSTANCE.userId.eq(userId)
				)
			));

		if (count > 0) {
			return true;
		}

		return false;
	}

	@Override
	public boolean isReviewer(
			long ctCollectionId, PermissionChecker permissionChecker)
		throws PortalException {

		User user = permissionChecker.getUser();

		if ((user == null) || user.isOnDemandUser()) {
			return false;
		}

		CTCollection ctCollection = _ctCollectionLocalService.getCTCollection(
			ctCollectionId);

		if (_ctCollectionModelResourcePermission.contains(
				permissionChecker, ctCollection, CTActionKeys.PUBLISH)) {

			return true;
		}

		if (!_ctCollectionModelResourcePermission.contains(
				permissionChecker, ctCollection, ActionKeys.VIEW)) {

			return false;
		}

		Group group = _groupLocalService.fetchGroup(
			ctCollection.getCompanyId(),
			_classNameLocalService.getClassNameId(CTCollection.class),
			ctCollectionId);

		if (group == null) {
			return false;
		}

		if (_userGroupRoleLocalService.hasUserGroupRole(
				user.getUserId(), group.getGroupId(),
				CTRoleConstants.PUBLICATIONS_REVIEWER) ||
			_userGroupRoleLocalService.hasUserGroupRole(
				user.getUserId(), group.getGroupId(),
				PublicationRoleConstants.NAME_VIEWER)) {

			return true;
		}

		return false;
	}

	@Override
	public void updateCTCollectionTemplateId(
			long ctCollectionId, long ctCollectionTemplateId)
		throws PortalException {

		CTCollection ctCollection = _ctCollectionLocalService.getCTCollection(
			ctCollectionId);

		_ctCollectionModelResourcePermission.check(
			PermissionThreadLocal.getPermissionChecker(), ctCollection,
			ActionKeys.UPDATE);

		JSONObject jsonObject = _getJSONObject(ctCollectionId);

		long currentCTCollectionTemplateId = jsonObject.getLong(
			"ctCollectionTemplateId");

		if (currentCTCollectionTemplateId == ctCollectionTemplateId) {
			return;
		}

		if (currentCTCollectionTemplateId > 0) {
			throw new CTLocalizedException(
				StringBundler.concat(
					"Unable to change the template of publication ",
					ctCollectionId),
				"the-template-of-a-publication-cannot-be-changed");
		}

		_ctCollectionTemplateLocalService.getCTCollectionTemplate(
			ctCollectionTemplateId);

		jsonObject.put("ctCollectionTemplateId", ctCollectionTemplateId);

		_updateJSONObject(
			ctCollection.getCompanyId(), ctCollectionId, jsonObject);
	}

	@Override
	public void updateCTReviewRules(
			long ctCollectionId, CTReviewRules ctReviewRules)
		throws PortalException {

		CTCollection ctCollection = _ctCollectionLocalService.getCTCollection(
			ctCollectionId);

		PermissionChecker permissionChecker =
			PermissionThreadLocal.getPermissionChecker();

		_ctCollectionModelResourcePermission.check(
			permissionChecker, ctCollection, ActionKeys.PERMISSIONS);

		Integer requiredApprovalsCount =
			ctReviewRules.getRequiredApprovalsCount();

		if ((requiredApprovalsCount != null) && (requiredApprovalsCount < 0)) {
			throw new IllegalArgumentException(
				"Required approvals count must not be negative");
		}

		CTReviewRules inheritedCTReviewRules = getInheritedCTReviewRules(
			ctCollectionId);

		CTReviewRules mergedCTReviewRules = ctReviewRules.merge(
			inheritedCTReviewRules);

		if (!permissionChecker.isCompanyAdmin() &&
			mergedCTReviewRules.isLooserThan(inheritedCTReviewRules)) {

			throw new CTLocalizedException(
				StringBundler.concat(
					"User ", permissionChecker.getUserId(),
					" cannot relax the review rules of publication ",
					ctCollectionId),
				"only-administrators-can-relax-the-review-rules-that-a-" +
					"publication-inherits");
		}

		JSONObject jsonObject = _getJSONObject(ctCollectionId);

		if (ctReviewRules.isEmpty()) {
			jsonObject.remove("reviewRules");
		}
		else {
			jsonObject.put("reviewRules", ctReviewRules.toJSONObject());
		}

		_updateJSONObject(
			ctCollection.getCompanyId(), ctCollectionId, jsonObject);
	}

	private int _getApprovalsCount(
		long ctCollectionId, CTReviewRules ctReviewRules,
		List<CTReview> ctReviews) {

		Set<Long> authorUserIds = new HashSet<>();

		if (!ctReviewRules.isAuthorApprovalAllowed()) {
			List<Long> userIds = _ctEntryLocalService.dslQuery(
				DSLQueryFactoryUtil.selectDistinct(
					CTEntryTable.INSTANCE.userId
				).from(
					CTEntryTable.INSTANCE
				).where(
					CTEntryTable.INSTANCE.ctCollectionId.eq(ctCollectionId)
				));

			authorUserIds.addAll(userIds);
		}

		int approvalsCount = 0;

		for (CTReview ctReview : ctReviews) {
			if (ctReview.isApproved() &&
				!authorUserIds.contains(ctReview.getUserId())) {

				approvalsCount++;
			}
		}

		return approvalsCount;
	}

	private String _getChangesFingerprint(long ctCollectionId) {
		try (SafeCloseable safeCloseable =
				CTCollectionThreadLocal.setProductionModeWithSafeCloseable()) {

			List<Object[]> results = _ctEntryLocalService.dslQuery(
				DSLQueryFactoryUtil.select(
					DSLFunctionFactoryUtil.count(
						CTEntryTable.INSTANCE.ctEntryId
					).as(
						"ctEntriesCount"
					),
					DSLFunctionFactoryUtil.max(
						CTEntryTable.INSTANCE.modifiedDate
					).as(
						"modifiedDate"
					)
				).from(
					CTEntryTable.INSTANCE
				).where(
					CTEntryTable.INSTANCE.ctCollectionId.eq(ctCollectionId)
				));

			Object[] result = results.get(0);

			long modifiedTime = 0;

			if (result[1] instanceof Date) {
				Date modifiedDate = (Date)result[1];

				modifiedTime = modifiedDate.getTime();
			}

			long mappingsHashCode = 0;

			for (CTMappingTableInfo ctMappingTableInfo :
					_ctCollectionLocalService.getCTMappingTableInfos(
						ctCollectionId)) {

				long addedMappingsHashCode = 0;

				for (Map.Entry<Long, Long> entry :
						ctMappingTableInfo.getAddedMappings()) {

					addedMappingsHashCode += entry.hashCode();
				}

				long removedMappingsHashCode = 0;

				for (Map.Entry<Long, Long> entry :
						ctMappingTableInfo.getRemovedMappings()) {

					removedMappingsHashCode += entry.hashCode();
				}

				mappingsHashCode += Objects.hash(
					ctMappingTableInfo.getTableName(), addedMappingsHashCode,
					removedMappingsHashCode);
			}

			return StringBundler.concat(
				GetterUtil.getLong(result[0]), StringPool.COLON, modifiedTime,
				StringPool.COLON, mappingsHashCode);
		}
	}

	private long _getClassNameId() {
		return _classNameLocalService.getClassNameId(CTCollection.class);
	}

	private JSONObject _getJSONObject(long ctCollectionId) {
		try (SafeCloseable safeCloseable =
				CTCollectionThreadLocal.setProductionModeWithSafeCloseable()) {

			JSONObject jsonObject = _jsonStorageEntryLocalService.getJSONObject(
				_getClassNameId(), ctCollectionId);

			if (jsonObject == null) {
				return _jsonFactory.createJSONObject();
			}

			return jsonObject;
		}
	}

	private List<CTReview> _getLatestCTReviews(long ctCollectionId) {
		Map<Long, CTReview> ctReviewsMap = new HashMap<>();

		for (CTReview ctReview : getCTReviews(ctCollectionId)) {
			ctReviewsMap.putIfAbsent(ctReview.getUserId(), ctReview);
		}

		List<CTReview> ctReviews = new ArrayList<>();

		for (CTReview ctReview : ctReviewsMap.values()) {
			if (!ctReview.isOutdated()) {
				ctReviews.add(ctReview);
			}
		}

		return ctReviews;
	}

	private void _updateJSONObject(
		long companyId, long ctCollectionId, JSONObject jsonObject) {

		try (SafeCloseable safeCloseable =
				CTCollectionThreadLocal.setProductionModeWithSafeCloseable()) {

			_jsonStorageEntryLocalService.updateJSONStorageEntries(
				companyId, _getClassNameId(), ctCollectionId,
				jsonObject.toString());
		}
	}

	@Reference
	private ClassNameLocalService _classNameLocalService;

	@Reference
	private ConfigurationProvider _configurationProvider;

	@Reference
	private CTCollectionLocalService _ctCollectionLocalService;

	@Reference(
		target = "(model.class.name=com.liferay.change.tracking.model.CTCollection)"
	)
	private ModelResourcePermission<CTCollection>
		_ctCollectionModelResourcePermission;

	@Reference
	private CTCollectionTemplateLocalService _ctCollectionTemplateLocalService;

	@Reference
	private CTEntryLocalService _ctEntryLocalService;

	@Reference
	private GroupLocalService _groupLocalService;

	@Reference
	private JSONFactory _jsonFactory;

	@Reference
	private JSONStorageEntryLocalService _jsonStorageEntryLocalService;

	@Reference
	private UserGroupRoleLocalService _userGroupRoleLocalService;

}