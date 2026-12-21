/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.change.tracking.internal.review.test;

import com.liferay.arquillian.extension.junit.bridge.junit.Arquillian;
import com.liferay.change.tracking.configuration.CTSettingsConfiguration;
import com.liferay.change.tracking.constants.CTActionKeys;
import com.liferay.change.tracking.exception.CTLocalizedException;
import com.liferay.change.tracking.model.CTCollection;
import com.liferay.change.tracking.model.CTCollectionTemplate;
import com.liferay.change.tracking.review.CTReview;
import com.liferay.change.tracking.review.CTReviewConstants;
import com.liferay.change.tracking.review.CTReviewManager;
import com.liferay.change.tracking.review.CTReviewRules;
import com.liferay.change.tracking.scheduler.PublishScheduler;
import com.liferay.change.tracking.service.CTCollectionLocalService;
import com.liferay.change.tracking.service.CTCollectionService;
import com.liferay.change.tracking.service.CTCollectionTemplateLocalService;
import com.liferay.journal.constants.JournalFolderConstants;
import com.liferay.journal.service.JournalFolderLocalService;
import com.liferay.journal.test.util.JournalFolderFixture;
import com.liferay.petra.lang.SafeCloseable;
import com.liferay.portal.configuration.test.util.CompanyConfigurationTemporarySwapper;
import com.liferay.portal.kernel.change.tracking.CTCollectionThreadLocal;
import com.liferay.portal.kernel.json.JSONUtil;
import com.liferay.portal.kernel.model.Group;
import com.liferay.portal.kernel.model.ResourceConstants;
import com.liferay.portal.kernel.model.Role;
import com.liferay.portal.kernel.model.User;
import com.liferay.portal.kernel.model.role.RoleConstants;
import com.liferay.portal.kernel.security.auth.PrincipalException;
import com.liferay.portal.kernel.security.permission.ActionKeys;
import com.liferay.portal.kernel.service.ResourcePermissionLocalService;
import com.liferay.portal.kernel.service.RoleLocalService;
import com.liferay.portal.kernel.test.rule.AggregateTestRule;
import com.liferay.portal.kernel.test.rule.DeleteAfterTestRun;
import com.liferay.portal.kernel.test.util.GroupTestUtil;
import com.liferay.portal.kernel.test.util.RandomTestUtil;
import com.liferay.portal.kernel.test.util.RoleTestUtil;
import com.liferay.portal.kernel.test.util.TestPropsValues;
import com.liferay.portal.kernel.test.util.UserTestUtil;
import com.liferay.portal.kernel.util.HashMapDictionaryBuilder;
import com.liferay.portal.kernel.workflow.WorkflowConstants;
import com.liferay.portal.test.rule.Inject;
import com.liferay.portal.test.rule.LiferayIntegrationTestRule;
import com.liferay.portal.test.rule.PermissionCheckerMethodTestRule;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import org.junit.Assert;
import org.junit.Before;
import org.junit.ClassRule;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * @author David Truong
 */
@RunWith(Arquillian.class)
public class CTReviewManagerTest {

	@ClassRule
	@Rule
	public static final AggregateTestRule aggregateTestRule =
		new AggregateTestRule(
			new LiferayIntegrationTestRule(),
			PermissionCheckerMethodTestRule.INSTANCE);

	@Before
	public void setUp() throws Exception {
		_group = GroupTestUtil.addGroup();

		_role = RoleTestUtil.addRole(RoleConstants.TYPE_REGULAR);

		for (String actionId :
				new String[] {
					ActionKeys.PERMISSIONS, ActionKeys.VIEW,
					CTActionKeys.PUBLISH
				}) {

			_resourcePermissionLocalService.addResourcePermission(
				_role.getCompanyId(), CTCollection.class.getName(),
				ResourceConstants.SCOPE_COMPANY,
				String.valueOf(_role.getCompanyId()), _role.getRoleId(),
				actionId);
		}

		_authorUser = _addUser();
		_reviewerUser1 = _addUser();
		_reviewerUser2 = _addUser();

		_ctCollection = _ctCollectionLocalService.addCTCollection(
			null, TestPropsValues.getCompanyId(), _authorUser.getUserId(), 0,
			RandomTestUtil.randomString(), null);

		_ctCollections.add(_ctCollection);

		_addChange();
	}

	@Test
	public void testAddCTReviewBlocksAuthorApproval() throws Exception {
		try (CompanyConfigurationTemporarySwapper
				companyConfigurationTemporarySwapper =
					_getCompanyConfigurationTemporarySwapper(false, true, 1)) {

			_addCTReview(_authorUser, CTReviewConstants.TYPE_APPROVED);

			Assert.fail();
		}
		catch (CTLocalizedException ctLocalizedException) {
			Assert.assertNotNull(ctLocalizedException);
		}

		Assert.assertTrue(
			_ctReviewManager.isAuthor(
				_ctCollection.getCtCollectionId(), _authorUser.getUserId()));
		Assert.assertFalse(
			_ctReviewManager.isAuthor(
				_ctCollection.getCtCollectionId(),
				_reviewerUser1.getUserId()));
		Assert.assertEquals(
			0,
			_ctReviewManager.getCTReviews(
				_ctCollection.getCtCollectionId()
			).size());

		_addCTReview(_authorUser, CTReviewConstants.TYPE_APPROVED);

		Assert.assertEquals(
			1,
			_ctReviewManager.getApprovalsCount(
				_ctCollection.getCtCollectionId()));
	}

	@Test
	public void testAddCTReviewRequiresReviewer() throws Exception {
		User user = UserTestUtil.addUser();

		try {
			_addCTReview(user, CTReviewConstants.TYPE_APPROVED);

			Assert.fail();
		}
		catch (PrincipalException principalException) {
			Assert.assertNotNull(principalException);
		}
	}

	@Test
	public void testCheckPublishBlocksAuthorPublish() throws Exception {
		try (CompanyConfigurationTemporarySwapper
				companyConfigurationTemporarySwapper =
					_getCompanyConfigurationTemporarySwapper(true, false, 0)) {

			_assertCheckPublishFails(_authorUser);

			_ctReviewManager.checkPublish(
				_ctCollection.getCtCollectionId(), _reviewerUser1.getUserId());
		}
	}

	@Test
	public void testCheckPublishRequiresApprovals() throws Exception {
		try (CompanyConfigurationTemporarySwapper
				companyConfigurationTemporarySwapper =
					_getCompanyConfigurationTemporarySwapper(true, true, 2)) {

			_assertCheckPublishFails(_reviewerUser1);

			_addCTReview(_reviewerUser1, CTReviewConstants.TYPE_APPROVED);
			_addCTReview(_reviewerUser1, CTReviewConstants.TYPE_APPROVED);

			Assert.assertEquals(
				1,
				_ctReviewManager.getApprovalsCount(
					_ctCollection.getCtCollectionId()));

			_assertCheckPublishFails(_reviewerUser1);

			_addCTReview(_reviewerUser2, CTReviewConstants.TYPE_APPROVED);

			Assert.assertEquals(
				2,
				_ctReviewManager.getApprovalsCount(
					_ctCollection.getCtCollectionId()));

			_ctReviewManager.checkPublish(
				_ctCollection.getCtCollectionId(), _reviewerUser1.getUserId());

			_addCTReview(
				_reviewerUser2, CTReviewConstants.TYPE_CHANGES_REQUESTED);

			Assert.assertTrue(
				_ctReviewManager.hasChangesRequested(
					_ctCollection.getCtCollectionId()));

			_assertCheckPublishFails(_reviewerUser1);
		}
	}

	@Test
	public void testCheckPublishWithAuthorApprovalsDisallowed()
		throws Exception {

		_addCTReview(_authorUser, CTReviewConstants.TYPE_APPROVED);
		_addCTReview(_reviewerUser1, CTReviewConstants.TYPE_APPROVED);

		try (CompanyConfigurationTemporarySwapper
				companyConfigurationTemporarySwapper =
					_getCompanyConfigurationTemporarySwapper(false, true, 2)) {

			Assert.assertEquals(
				1,
				_ctReviewManager.getApprovalsCount(
					_ctCollection.getCtCollectionId()));

			_assertCheckPublishFails(_reviewerUser1);
		}
	}

	@Test
	public void testModifyingChangesOutdatesReviews() throws Exception {
		try (CompanyConfigurationTemporarySwapper
				companyConfigurationTemporarySwapper =
					_getCompanyConfigurationTemporarySwapper(true, true, 1)) {

			_addCTReview(_reviewerUser1, CTReviewConstants.TYPE_APPROVED);

			_ctReviewManager.checkPublish(
				_ctCollection.getCtCollectionId(), _reviewerUser1.getUserId());

			_addChange();

			Assert.assertEquals(
				0,
				_ctReviewManager.getApprovalsCount(
					_ctCollection.getCtCollectionId()));

			List<CTReview> ctReviews = _ctReviewManager.getCTReviews(
				_ctCollection.getCtCollectionId());

			Assert.assertEquals(ctReviews.toString(), 1, ctReviews.size());

			CTReview ctReview = ctReviews.get(0);

			Assert.assertTrue(ctReview.isApproved());
			Assert.assertTrue(ctReview.isOutdated());

			_assertCheckPublishFails(_reviewerUser1);

			_addCTReview(
				_reviewerUser2, CTReviewConstants.TYPE_CHANGES_REQUESTED);

			_addChange();

			Assert.assertFalse(
				_ctReviewManager.hasChangesRequested(
					_ctCollection.getCtCollectionId()));
		}
	}

	@Test
	public void testPublishCTCollection() throws Exception {
		try (CompanyConfigurationTemporarySwapper
				companyConfigurationTemporarySwapper =
					_getCompanyConfigurationTemporarySwapper(true, true, 1)) {

			UserTestUtil.setUser(_reviewerUser1);

			try {
				_ctCollectionService.publishCTCollection(
					_reviewerUser1.getUserId(),
					_ctCollection.getCtCollectionId());

				Assert.fail();
			}
			catch (CTLocalizedException ctLocalizedException) {
				Assert.assertNotNull(ctLocalizedException);
			}

			_ctCollection = _ctCollectionLocalService.getCTCollection(
				_ctCollection.getCtCollectionId());

			Assert.assertEquals(
				WorkflowConstants.STATUS_DRAFT, _ctCollection.getStatus());

			_addCTReview(_reviewerUser2, CTReviewConstants.TYPE_APPROVED);

			UserTestUtil.setUser(_reviewerUser1);

			_ctCollectionService.publishCTCollection(
				_reviewerUser1.getUserId(), _ctCollection.getCtCollectionId());

			_ctCollection = _ctCollectionLocalService.getCTCollection(
				_ctCollection.getCtCollectionId());

			Assert.assertEquals(
				WorkflowConstants.STATUS_APPROVED, _ctCollection.getStatus());
		}
	}

	@Test
	public void testSchedulePublish() throws Exception {
		try (CompanyConfigurationTemporarySwapper
				companyConfigurationTemporarySwapper =
					_getCompanyConfigurationTemporarySwapper(true, true, 1)) {

			UserTestUtil.setUser(_reviewerUser1);

			try {
				_publishScheduler.schedulePublish(
					_ctCollection.getCtCollectionId(),
					_reviewerUser1.getUserId(),
					new Date(System.currentTimeMillis() + 60000));

				Assert.fail();
			}
			catch (CTLocalizedException ctLocalizedException) {
				Assert.assertNotNull(ctLocalizedException);
			}

			_ctCollection = _ctCollectionLocalService.getCTCollection(
				_ctCollection.getCtCollectionId());

			Assert.assertNull(_ctCollection.getScheduledDate());
			Assert.assertEquals(
				WorkflowConstants.STATUS_DRAFT, _ctCollection.getStatus());
		}
	}

	@Test
	public void testUpdateCTCollectionTemplateId() throws Exception {
		CTCollectionTemplate ctCollectionTemplate =
			_ctCollectionTemplateLocalService.addCTCollectionTemplate(
				TestPropsValues.getUserId(), RandomTestUtil.randomString(),
				RandomTestUtil.randomString(),
				JSONUtil.put(
					"reviewRules",
					JSONUtil.put(
						"authorPublishAllowed", false
					).put(
						"requiredApprovalsCount", 2
					)
				).toString());

		_ctCollectionTemplates.add(ctCollectionTemplate);

		try (CompanyConfigurationTemporarySwapper
				companyConfigurationTemporarySwapper =
					_getCompanyConfigurationTemporarySwapper(true, true, 1)) {

			_ctReviewManager.updateCTCollectionTemplateId(
				_ctCollection.getCtCollectionId(),
				ctCollectionTemplate.getCtCollectionTemplateId());

			Assert.assertEquals(
				ctCollectionTemplate.getCtCollectionTemplateId(),
				_ctReviewManager.getCTCollectionTemplateId(
					_ctCollection.getCtCollectionId()));

			CTReviewRules ctReviewRules =
				_ctReviewManager.getEffectiveCTReviewRules(
					_ctCollection.getCtCollectionId());

			Assert.assertTrue(ctReviewRules.isAuthorApprovalAllowed());
			Assert.assertFalse(ctReviewRules.isAuthorPublishAllowed());
			Assert.assertEquals(
				Integer.valueOf(2), ctReviewRules.getRequiredApprovalsCount());

			_addCTReview(_reviewerUser1, CTReviewConstants.TYPE_APPROVED);

			_assertCheckPublishFails(_reviewerUser1);

			_addCTReview(_reviewerUser2, CTReviewConstants.TYPE_APPROVED);

			_ctReviewManager.checkPublish(
				_ctCollection.getCtCollectionId(), _reviewerUser1.getUserId());

			_assertCheckPublishFails(_authorUser);
		}

		CTCollectionTemplate otherCTCollectionTemplate =
			_ctCollectionTemplateLocalService.addCTCollectionTemplate(
				TestPropsValues.getUserId(), RandomTestUtil.randomString(),
				RandomTestUtil.randomString(), "{}");

		_ctCollectionTemplates.add(otherCTCollectionTemplate);

		try {
			_ctReviewManager.updateCTCollectionTemplateId(
				_ctCollection.getCtCollectionId(),
				otherCTCollectionTemplate.getCtCollectionTemplateId());

			Assert.fail();
		}
		catch (CTLocalizedException ctLocalizedException) {
			Assert.assertEquals(
				ctCollectionTemplate.getCtCollectionTemplateId(),
				_ctReviewManager.getCTCollectionTemplateId(
					_ctCollection.getCtCollectionId()));
		}
	}

	@Test
	public void testUpdateCTReviewRules() throws Exception {
		try (CompanyConfigurationTemporarySwapper
				companyConfigurationTemporarySwapper =
					_getCompanyConfigurationTemporarySwapper(true, true, 1)) {

			UserTestUtil.setUser(_reviewerUser1);

			try {
				_ctReviewManager.updateCTReviewRules(
					_ctCollection.getCtCollectionId(),
					new CTReviewRules(null, null, 0));

				Assert.fail();
			}
			catch (CTLocalizedException ctLocalizedException) {
				Assert.assertTrue(
					_ctReviewManager.getCTCollectionCTReviewRules(
						_ctCollection.getCtCollectionId()
					).isEmpty());
			}

			_ctReviewManager.updateCTReviewRules(
				_ctCollection.getCtCollectionId(),
				new CTReviewRules(false, null, 2));

			CTReviewRules ctReviewRules =
				_ctReviewManager.getEffectiveCTReviewRules(
					_ctCollection.getCtCollectionId());

			Assert.assertFalse(ctReviewRules.isAuthorApprovalAllowed());
			Assert.assertTrue(ctReviewRules.isAuthorPublishAllowed());
			Assert.assertEquals(
				Integer.valueOf(2), ctReviewRules.getRequiredApprovalsCount());

			_addCTReview(_reviewerUser1, CTReviewConstants.TYPE_APPROVED);

			_assertCheckPublishFails(_reviewerUser1);

			_ctReviewManager.updateCTReviewRules(
				_ctCollection.getCtCollectionId(),
				new CTReviewRules(null, null, 0));

			_ctReviewManager.checkPublish(
				_ctCollection.getCtCollectionId(), _reviewerUser1.getUserId());

			_ctReviewManager.updateCTReviewRules(
				_ctCollection.getCtCollectionId(),
				new CTReviewRules(null, null, null));

			Assert.assertTrue(
				_ctReviewManager.getCTCollectionCTReviewRules(
					_ctCollection.getCtCollectionId()
				).isEmpty());

			_ctReviewManager.checkPublish(
				_ctCollection.getCtCollectionId(), _reviewerUser1.getUserId());

			Assert.assertEquals(
				1,
				_ctReviewManager.getApprovalsCount(
					_ctCollection.getCtCollectionId()));
		}
	}

	private void _addChange() throws Exception {
		UserTestUtil.setUser(_authorUser);

		try (SafeCloseable safeCloseable =
				CTCollectionThreadLocal.setCTCollectionIdWithSafeCloseable(
					_ctCollection.getCtCollectionId())) {

			_journalFolderFixture.addFolder(
				_authorUser.getUserId(), _group.getGroupId(),
				JournalFolderConstants.DEFAULT_PARENT_FOLDER_ID,
				RandomTestUtil.randomString());
		}
		finally {
			UserTestUtil.setUser(TestPropsValues.getUser());
		}
	}

	private void _addCTReview(User user, int type) throws Exception {
		UserTestUtil.setUser(user);

		try {
			_ctReviewManager.addCTReview(
				_ctCollection.getCtCollectionId(), type,
				RandomTestUtil.randomString());
		}
		finally {
			UserTestUtil.setUser(TestPropsValues.getUser());
		}
	}

	private User _addUser() throws Exception {
		User user = UserTestUtil.addGroupUser(
			_group, RoleConstants.SITE_MEMBER);

		_roleLocalService.addUserRole(user.getUserId(), _role);

		return user;
	}

	private void _assertCheckPublishFails(User user) throws Exception {
		try {
			_ctReviewManager.checkPublish(
				_ctCollection.getCtCollectionId(), user.getUserId());

			Assert.fail();
		}
		catch (CTLocalizedException ctLocalizedException) {
			Assert.assertNotNull(ctLocalizedException);
		}
	}

	private CompanyConfigurationTemporarySwapper
			_getCompanyConfigurationTemporarySwapper(
				boolean authorApprovalAllowed, boolean authorPublishAllowed,
				int requiredApprovalsCount)
		throws Exception {

		return new CompanyConfigurationTemporarySwapper(
			TestPropsValues.getCompanyId(),
			CTSettingsConfiguration.class.getName(),
			HashMapDictionaryBuilder.<String, Object>put(
				"authorApprovalAllowed", authorApprovalAllowed
			).put(
				"authorPublishAllowed", authorPublishAllowed
			).put(
				"requiredApprovalsCount", requiredApprovalsCount
			).build());
	}

	@Inject
	private static JournalFolderLocalService _journalFolderLocalService;

	private User _authorUser;
	private CTCollection _ctCollection;

	@Inject
	private CTCollectionLocalService _ctCollectionLocalService;

	@DeleteAfterTestRun
	private final List<CTCollection> _ctCollections = new ArrayList<>();

	@Inject
	private CTCollectionService _ctCollectionService;

	@Inject
	private CTCollectionTemplateLocalService _ctCollectionTemplateLocalService;

	@DeleteAfterTestRun
	private final List<CTCollectionTemplate> _ctCollectionTemplates =
		new ArrayList<>();

	@Inject
	private CTReviewManager _ctReviewManager;

	private Group _group;

	private final JournalFolderFixture _journalFolderFixture =
		new JournalFolderFixture(_journalFolderLocalService);

	@Inject
	private PublishScheduler _publishScheduler;

	@Inject
	private ResourcePermissionLocalService _resourcePermissionLocalService;

	private User _reviewerUser1;
	private User _reviewerUser2;
	private Role _role;

	@Inject
	private RoleLocalService _roleLocalService;

}