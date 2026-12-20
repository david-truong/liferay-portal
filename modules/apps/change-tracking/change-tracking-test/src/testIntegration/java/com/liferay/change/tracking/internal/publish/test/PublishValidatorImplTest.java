/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.change.tracking.internal.publish.test;

import com.liferay.arquillian.extension.junit.bridge.junit.Arquillian;
import com.liferay.change.tracking.configuration.CTSettingsConfiguration;
import com.liferay.change.tracking.constants.CTConstants;
import com.liferay.change.tracking.exception.CTPublishBlockedException;
import com.liferay.change.tracking.model.CTCollection;
import com.liferay.change.tracking.model.CTEntry;
import com.liferay.change.tracking.publish.PublishBlocker;
import com.liferay.change.tracking.publish.PublishValidator;
import com.liferay.change.tracking.service.CTCollectionLocalService;
import com.liferay.change.tracking.service.CTEntryLocalService;
import com.liferay.document.library.kernel.model.DLFolderConstants;
import com.liferay.document.library.kernel.service.DLAppLocalService;
import com.liferay.petra.function.transform.TransformUtil;
import com.liferay.petra.lang.SafeCloseable;
import com.liferay.petra.string.StringBundler;
import com.liferay.portal.configuration.test.util.CompanyConfigurationTemporarySwapper;
import com.liferay.portal.kernel.change.tracking.CTCollectionThreadLocal;
import com.liferay.portal.kernel.model.Group;
import com.liferay.portal.kernel.test.rule.AggregateTestRule;
import com.liferay.portal.kernel.test.rule.DeleteAfterTestRun;
import com.liferay.portal.kernel.test.util.GroupTestUtil;
import com.liferay.portal.kernel.test.util.RandomTestUtil;
import com.liferay.portal.kernel.test.util.ServiceContextTestUtil;
import com.liferay.portal.kernel.test.util.TestPropsValues;
import com.liferay.portal.kernel.util.ContentTypes;
import com.liferay.portal.kernel.util.HashMapDictionaryBuilder;
import com.liferay.portal.kernel.util.LocaleUtil;
import com.liferay.portal.test.rule.Inject;
import com.liferay.portal.test.rule.LiferayIntegrationTestRule;
import com.liferay.portal.test.rule.PermissionCheckerMethodTestRule;

import java.util.Arrays;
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
public class PublishValidatorImplTest {

	@ClassRule
	@Rule
	public static final AggregateTestRule aggregateTestRule =
		new AggregateTestRule(
			new LiferayIntegrationTestRule(),
			PermissionCheckerMethodTestRule.INSTANCE);

	@Before
	public void setUp() throws Exception {
		_ctCollection = _ctCollectionLocalService.addCTCollection(
			null, TestPropsValues.getCompanyId(), TestPropsValues.getUserId(),
			0, RandomTestUtil.randomString(), null);

		_group = GroupTestUtil.addGroup();
	}

	@Test
	public void testGetPublishBlockers() throws Exception {
		String externalReferenceCode = RandomTestUtil.randomString();

		try (SafeCloseable safeCloseable =
				CTCollectionThreadLocal.setCTCollectionIdWithSafeCloseable(
					_ctCollection.getCtCollectionId())) {

			_addFileEntry(externalReferenceCode);
		}

		_addFileEntry(externalReferenceCode);

		_addCTEntry(RandomTestUtil.nextLong());

		try (CompanyConfigurationTemporarySwapper
				companyConfigurationTemporarySwapper =
					new CompanyConfigurationTemporarySwapper(
						TestPropsValues.getCompanyId(),
						CTSettingsConfiguration.class.getName(),
						HashMapDictionaryBuilder.<String, Object>put(
							"schemaVersionCheckEnabled", true
						).build())) {

			_ctCollection.setSchemaVersionId(RandomTestUtil.nextLong());

			_ctCollection = _ctCollectionLocalService.updateCTCollection(
				_ctCollection);

			Assert.assertEquals(
				Arrays.asList(
					PublishBlocker.TYPE_OUT_OF_DATE,
					PublishBlocker.TYPE_MISSING_SERVICE),
				_getTypes(
					_publishValidator.getPublishBlockers(
						_ctCollection, false)));
			Assert.assertEquals(
				Arrays.asList(
					PublishBlocker.TYPE_OUT_OF_DATE,
					PublishBlocker.TYPE_MISSING_SERVICE,
					PublishBlocker.TYPE_UNRESOLVED_CONFLICTS),
				_getTypes(
					_publishValidator.getPublishBlockers(_ctCollection, true)));
		}
	}

	@Test
	public void testGetPublishBlockersWhenCTCollectionIsEmpty()
		throws Exception {

		List<PublishBlocker> publishBlockers =
			_publishValidator.getPublishBlockers(_ctCollection, true);

		Assert.assertEquals(
			Arrays.asList(PublishBlocker.TYPE_EMPTY),
			_getTypes(publishBlockers));

		PublishBlocker publishBlocker = publishBlockers.get(0);

		Assert.assertEquals(
			StringBundler.concat(
				"Unable to publish \"", _ctCollection.getName(),
				"\" because it has no changes."),
			publishBlocker.getLocalizedMessage(LocaleUtil.US));
		Assert.assertEquals(
			"Add changes to the publication before publishing it.",
			publishBlocker.getLocalizedRemediation(LocaleUtil.US));
	}

	@Test
	public void testValidate() throws Exception {
		try (SafeCloseable safeCloseable =
				CTCollectionThreadLocal.setCTCollectionIdWithSafeCloseable(
					_ctCollection.getCtCollectionId())) {

			_addFileEntry(RandomTestUtil.randomString());
		}

		_publishValidator.validate(_ctCollection);

		long modelClassNameId = RandomTestUtil.nextLong();

		_addCTEntry(modelClassNameId);

		try {
			_publishValidator.validate(_ctCollection);

			Assert.fail();
		}
		catch (CTPublishBlockedException ctPublishBlockedException) {
			Assert.assertEquals(
				StringBundler.concat(
					"Unable to publish ", _ctCollection.getName(),
					" because service for ", modelClassNameId, " is missing"),
				ctPublishBlockedException.getMessage());
			Assert.assertEquals(
				Arrays.asList(PublishBlocker.TYPE_MISSING_SERVICE),
				_getTypes(ctPublishBlockedException.getPublishBlockers()));
		}
	}

	private void _addCTEntry(long modelClassNameId) throws Exception {
		CTEntry ctEntry = _ctEntryLocalService.createCTEntry(
			RandomTestUtil.nextLong());

		ctEntry.setCompanyId(_ctCollection.getCompanyId());
		ctEntry.setUserId(_ctCollection.getUserId());
		ctEntry.setCtCollectionId(_ctCollection.getCtCollectionId());
		ctEntry.setModelClassNameId(modelClassNameId);
		ctEntry.setModelClassPK(RandomTestUtil.nextLong());
		ctEntry.setChangeType(CTConstants.CT_CHANGE_TYPE_ADDITION);

		_ctEntryLocalService.addCTEntry(ctEntry);
	}

	private void _addFileEntry(String externalReferenceCode) throws Exception {
		_dlAppLocalService.addFileEntry(
			externalReferenceCode, TestPropsValues.getUserId(),
			_group.getGroupId(), DLFolderConstants.DEFAULT_PARENT_FOLDER_ID,
			RandomTestUtil.randomString() + ".txt", ContentTypes.TEXT_PLAIN,
			RandomTestUtil.randomBytes(), null, null, null,
			ServiceContextTestUtil.getServiceContext(_group.getGroupId()));
	}

	private List<String> _getTypes(List<PublishBlocker> publishBlockers) {
		return TransformUtil.transform(
			publishBlockers, PublishBlocker::getType);
	}

	@DeleteAfterTestRun
	private CTCollection _ctCollection;

	@Inject
	private CTCollectionLocalService _ctCollectionLocalService;

	@Inject
	private CTEntryLocalService _ctEntryLocalService;

	@Inject
	private DLAppLocalService _dlAppLocalService;

	@DeleteAfterTestRun
	private Group _group;

	@Inject
	private PublishValidator _publishValidator;

}