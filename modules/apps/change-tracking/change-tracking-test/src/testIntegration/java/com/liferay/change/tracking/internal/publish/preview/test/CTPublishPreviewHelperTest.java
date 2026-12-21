/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.change.tracking.internal.publish.preview.test;

import com.liferay.arquillian.extension.junit.bridge.junit.Arquillian;
import com.liferay.change.tracking.configuration.CTSettingsConfiguration;
import com.liferay.change.tracking.model.CTCollection;
import com.liferay.change.tracking.publish.preview.CTPublishPreview;
import com.liferay.change.tracking.publish.preview.CTPublishPreviewChangeCount;
import com.liferay.change.tracking.publish.preview.CTPublishPreviewConflict;
import com.liferay.change.tracking.publish.preview.CTPublishPreviewFriendlyURLChange;
import com.liferay.change.tracking.publish.preview.CTPublishPreviewHelper;
import com.liferay.change.tracking.service.CTCollectionLocalService;
import com.liferay.change.tracking.service.CTEntryLocalService;
import com.liferay.change.tracking.service.persistence.CTAutoResolutionInfoUtil;
import com.liferay.layout.test.util.LayoutTestUtil;
import com.liferay.petra.lang.SafeCloseable;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.configuration.test.util.CompanyConfigurationTemporarySwapper;
import com.liferay.portal.kernel.change.tracking.CTCollectionThreadLocal;
import com.liferay.portal.kernel.model.Group;
import com.liferay.portal.kernel.model.Layout;
import com.liferay.portal.kernel.model.LayoutFriendlyURL;
import com.liferay.portal.kernel.service.ClassNameLocalService;
import com.liferay.portal.kernel.service.LayoutFriendlyURLLocalService;
import com.liferay.portal.kernel.service.LayoutLocalService;
import com.liferay.portal.kernel.service.ServiceContext;
import com.liferay.portal.kernel.test.rule.AggregateTestRule;
import com.liferay.portal.kernel.test.rule.DeleteAfterTestRun;
import com.liferay.portal.kernel.test.util.GroupTestUtil;
import com.liferay.portal.kernel.test.util.RandomTestUtil;
import com.liferay.portal.kernel.test.util.ServiceContextTestUtil;
import com.liferay.portal.kernel.test.util.TestPropsValues;
import com.liferay.portal.kernel.util.HashMapDictionaryBuilder;
import com.liferay.portal.kernel.util.LocaleUtil;
import com.liferay.portal.test.rule.Inject;
import com.liferay.portal.test.rule.LiferayIntegrationTestRule;

import java.util.Arrays;
import java.util.Objects;
import java.util.Set;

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
public class CTPublishPreviewHelperTest {

	@ClassRule
	@Rule
	public static final AggregateTestRule aggregateTestRule =
		new LiferayIntegrationTestRule();

	@Before
	public void setUp() throws Exception {
		_ctCollection = _ctCollectionLocalService.addCTCollection(
			null, TestPropsValues.getCompanyId(), TestPropsValues.getUserId(),
			0, RandomTestUtil.randomString(), null);
		_group = GroupTestUtil.addGroup();
	}

	@Test
	public void testGetCTPublishPreview() throws Exception {
		Layout layout1 = LayoutTestUtil.addTypePortletLayout(_group);
		Layout layout2 = LayoutTestUtil.addTypePortletLayout(_group);
		Layout layout3 = LayoutTestUtil.addTypePortletLayout(_group);
		Layout layout4 = LayoutTestUtil.addTypePortletLayout(_group);

		String friendlyURL = StringPool.SLASH + RandomTestUtil.randomString();
		String languageId = LocaleUtil.toLanguageId(LocaleUtil.SPAIN);
		ServiceContext serviceContext =
			ServiceContextTestUtil.getServiceContext(_group.getGroupId());

		Layout layout5 = null;

		try (SafeCloseable safeCloseable =
				CTCollectionThreadLocal.setCTCollectionIdWithSafeCloseable(
					_ctCollection.getCtCollectionId())) {

			_layoutFriendlyURLLocalService.addLayoutFriendlyURL(
				TestPropsValues.getUserId(), layout1.getCompanyId(),
				layout1.getGroupId(), layout1.getPlid(),
				layout1.isPrivateLayout(), friendlyURL, languageId,
				serviceContext);

			layout2 = _layoutLocalService.getLayout(layout2.getPlid());

			layout2.setHidden(true);

			_layoutLocalService.updateLayout(layout2);

			_layoutLocalService.deleteLayout(layout3.getPlid());

			layout5 = LayoutTestUtil.addTypePortletLayout(_group);
		}

		_layoutFriendlyURLLocalService.addLayoutFriendlyURL(
			TestPropsValues.getUserId(), layout4.getCompanyId(),
			layout4.getGroupId(), layout4.getPlid(), layout4.isPrivateLayout(),
			friendlyURL, languageId, serviceContext);

		String ctEntriesString = String.valueOf(
			_ctEntryLocalService.getCTCollectionCTEntries(
				_ctCollection.getCtCollectionId()));

		try (CompanyConfigurationTemporarySwapper
				companyConfigurationTemporarySwapper =
					new CompanyConfigurationTemporarySwapper(
						TestPropsValues.getCompanyId(),
						CTSettingsConfiguration.class.getName(),
						HashMapDictionaryBuilder.<String, Object>put(
							"automaticFriendlyURLConflictResolutionEnabled",
							false
						).build())) {

			CTPublishPreview ctPublishPreview =
				_ctPublishPreviewHelper.getCTPublishPreview(
					_ctCollection.getCtCollectionId(), LocaleUtil.US);

			CTPublishPreviewChangeCount ctPublishPreviewChangeCount =
				_getCTPublishPreviewChangeCount(
					ctPublishPreview, _group.getGroupId(),
					_classNameLocalService.getClassNameId(Layout.class));

			Assert.assertEquals(
				1, ctPublishPreviewChangeCount.getAdditionCount());
			Assert.assertEquals(
				1, ctPublishPreviewChangeCount.getDeletionCount());
			Assert.assertEquals(
				1, ctPublishPreviewChangeCount.getModificationCount());

			Set<Long> plids = ctPublishPreview.getPlids();

			Assert.assertTrue(
				plids.toString(),
				plids.containsAll(
					Arrays.asList(
						layout1.getPlid(), layout2.getPlid(), layout3.getPlid(),
						layout5.getPlid())));

			Assert.assertTrue(ctPublishPreview.isLatestCTSchemaVersion());

			_assertCTPublishPreview(
				ctPublishPreview, friendlyURL, languageId, layout1.getPlid(),
				false);
		}

		try (CompanyConfigurationTemporarySwapper
				companyConfigurationTemporarySwapper =
					new CompanyConfigurationTemporarySwapper(
						TestPropsValues.getCompanyId(),
						CTSettingsConfiguration.class.getName(),
						HashMapDictionaryBuilder.<String, Object>put(
							"automaticFriendlyURLConflictResolutionEnabled",
							true
						).build())) {

			_assertCTPublishPreview(
				_ctPublishPreviewHelper.getCTPublishPreview(
					_ctCollection.getCtCollectionId(), LocaleUtil.US),
				friendlyURL + StringPool.DASH + 1, languageId,
				layout1.getPlid(), true);
		}

		Assert.assertEquals(
			0,
			CTAutoResolutionInfoUtil.countByCtCollectionId(
				_ctCollection.getCtCollectionId()));
		Assert.assertEquals(
			ctEntriesString,
			String.valueOf(
				_ctEntryLocalService.getCTCollectionCTEntries(
					_ctCollection.getCtCollectionId())));

		try (SafeCloseable safeCloseable =
				CTCollectionThreadLocal.setCTCollectionIdWithSafeCloseable(
					_ctCollection.getCtCollectionId())) {

			LayoutFriendlyURL layoutFriendlyURL =
				_layoutFriendlyURLLocalService.fetchLayoutFriendlyURL(
					layout1.getPlid(), languageId, false);

			Assert.assertEquals(
				friendlyURL, layoutFriendlyURL.getFriendlyURL());
		}
	}

	private void _assertCTPublishPreview(
		CTPublishPreview ctPublishPreview, String expectedFriendlyURL,
		String languageId, long plid, boolean resolved) {

		Assert.assertEquals(
			!resolved, ctPublishPreview.hasUnresolvedConflicts());

		long modelClassNameId = _classNameLocalService.getClassNameId(
			LayoutFriendlyURL.class);

		CTPublishPreviewConflict ctPublishPreviewConflict = null;

		for (CTPublishPreviewConflict curCTPublishPreviewConflict :
				ctPublishPreview.getCTPublishPreviewConflicts()) {

			if (curCTPublishPreviewConflict.getModelClassNameId() ==
					modelClassNameId) {

				ctPublishPreviewConflict = curCTPublishPreviewConflict;
			}
		}

		Assert.assertNotNull(ctPublishPreviewConflict);
		Assert.assertEquals(resolved, ctPublishPreviewConflict.isResolved());

		CTPublishPreviewFriendlyURLChange ctPublishPreviewFriendlyURLChange =
			null;

		for (CTPublishPreviewFriendlyURLChange
				curCTPublishPreviewFriendlyURLChange :
					ctPublishPreview.getCTPublishPreviewFriendlyURLChanges()) {

			if ((curCTPublishPreviewFriendlyURLChange.getPlid() == plid) &&
				Objects.equals(
					curCTPublishPreviewFriendlyURLChange.getLanguageId(),
					languageId)) {

				ctPublishPreviewFriendlyURLChange =
					curCTPublishPreviewFriendlyURLChange;
			}
		}

		Assert.assertNotNull(ctPublishPreviewFriendlyURLChange);
		Assert.assertEquals(
			resolved,
			ctPublishPreviewFriendlyURLChange.isAutomaticallyResolved());
		Assert.assertNull(
			ctPublishPreviewFriendlyURLChange.getProductionFriendlyURL());
		Assert.assertEquals(
			expectedFriendlyURL,
			ctPublishPreviewFriendlyURLChange.getPublicationFriendlyURL());
	}

	private CTPublishPreviewChangeCount _getCTPublishPreviewChangeCount(
		CTPublishPreview ctPublishPreview, long groupId,
		long modelClassNameId) {

		for (CTPublishPreviewChangeCount ctPublishPreviewChangeCount :
				ctPublishPreview.getCTPublishPreviewChangeCounts()) {

			if ((ctPublishPreviewChangeCount.getGroupId() == groupId) &&
				(ctPublishPreviewChangeCount.getModelClassNameId() ==
					modelClassNameId)) {

				return ctPublishPreviewChangeCount;
			}
		}

		throw new AssertionError(
			"No change count for model class name ID " + modelClassNameId);
	}

	@Inject
	private ClassNameLocalService _classNameLocalService;

	@DeleteAfterTestRun
	private CTCollection _ctCollection;

	@Inject
	private CTCollectionLocalService _ctCollectionLocalService;

	@Inject
	private CTEntryLocalService _ctEntryLocalService;

	@Inject
	private CTPublishPreviewHelper _ctPublishPreviewHelper;

	@DeleteAfterTestRun
	private Group _group;

	@Inject
	private LayoutFriendlyURLLocalService _layoutFriendlyURLLocalService;

	@Inject
	private LayoutLocalService _layoutLocalService;

}
