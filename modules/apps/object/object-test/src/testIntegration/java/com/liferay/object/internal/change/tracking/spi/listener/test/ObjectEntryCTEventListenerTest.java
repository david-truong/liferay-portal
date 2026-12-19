/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.object.internal.change.tracking.spi.listener.test;

import com.liferay.arquillian.extension.junit.bridge.junit.Arquillian;
import com.liferay.change.tracking.model.CTCollection;
import com.liferay.change.tracking.service.CTCollectionLocalService;
import com.liferay.change.tracking.service.CTCollectionServiceUtil;
import com.liferay.object.constants.ObjectDefinitionConstants;
import com.liferay.object.constants.ObjectEntryConstants;
import com.liferay.object.field.builder.TextObjectFieldBuilder;
import com.liferay.object.model.ObjectDefinition;
import com.liferay.object.model.ObjectEntry;
import com.liferay.object.related.models.test.util.ObjectEntryTestUtil;
import com.liferay.object.service.ObjectEntryLocalService;
import com.liferay.object.test.util.ObjectDefinitionTestUtil;
import com.liferay.petra.lang.SafeCloseable;
import com.liferay.portal.kernel.change.tracking.CTCollectionThreadLocal;
import com.liferay.portal.kernel.test.rule.AggregateTestRule;
import com.liferay.portal.kernel.test.rule.DeleteAfterTestRun;
import com.liferay.portal.kernel.test.util.RandomTestUtil;
import com.liferay.portal.kernel.test.util.ServiceContextTestUtil;
import com.liferay.portal.kernel.test.util.TestPropsValues;
import com.liferay.portal.kernel.util.HashMapBuilder;
import com.liferay.portal.test.rule.Inject;
import com.liferay.portal.test.rule.LiferayIntegrationTestRule;
import com.liferay.portal.test.rule.PermissionCheckerMethodTestRule;

import java.io.Serializable;

import java.util.Collections;
import java.util.Map;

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
public class ObjectEntryCTEventListenerTest {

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
	}

	@Test
	public void testPublishAddedObjectEntry() throws Exception {
		_objectDefinition = _publishObjectDefinition(true);

		ObjectEntry objectEntry = null;

		try (SafeCloseable safeCloseable =
				CTCollectionThreadLocal.setCTCollectionIdWithSafeCloseable(
					_ctCollection.getCtCollectionId())) {

			objectEntry = ObjectEntryTestUtil.addObjectEntry(
				0, _objectDefinition.getObjectDefinitionId(), _getValues("A"));
		}

		Assert.assertNull(
			_objectEntryLocalService.fetchObjectEntry(
				objectEntry.getObjectEntryId()));

		_publishCTCollection();

		objectEntry = _objectEntryLocalService.getObjectEntry(
			objectEntry.getObjectEntryId());

		Assert.assertEquals("A", _getTextValue(objectEntry));
		Assert.assertEquals(1, objectEntry.getVersion());
	}

	@Test
	public void testPublishDeletedObjectEntry() throws Exception {
		_objectDefinition = _publishObjectDefinition(true);

		ObjectEntry objectEntry = ObjectEntryTestUtil.addObjectEntry(
			0, _objectDefinition.getObjectDefinitionId(), _getValues("A"));

		try (SafeCloseable safeCloseable =
				CTCollectionThreadLocal.setCTCollectionIdWithSafeCloseable(
					_ctCollection.getCtCollectionId())) {

			_objectEntryLocalService.deleteObjectEntry(
				objectEntry.getObjectEntryId());

			Assert.assertNull(
				_objectEntryLocalService.fetchObjectEntry(
					objectEntry.getObjectEntryId()));
		}

		Assert.assertEquals(
			"A",
			_getTextValue(
				_objectEntryLocalService.getObjectEntry(
					objectEntry.getObjectEntryId())));

		_publishCTCollection();

		Assert.assertNull(
			_objectEntryLocalService.fetchObjectEntry(
				objectEntry.getObjectEntryId()));
	}

	@Test
	public void testPublishUpdatedObjectEntry() throws Exception {
		_objectDefinition = _publishObjectDefinition(true);

		ObjectEntry objectEntry = ObjectEntryTestUtil.addObjectEntry(
			0, _objectDefinition.getObjectDefinitionId(), _getValues("A"));

		ObjectEntry draftObjectEntry = null;

		try (SafeCloseable safeCloseable =
				CTCollectionThreadLocal.setCTCollectionIdWithSafeCloseable(
					_ctCollection.getCtCollectionId())) {

			draftObjectEntry = _objectEntryLocalService.updateObjectEntry(
				TestPropsValues.getUserId(), objectEntry.getObjectEntryId(),
				objectEntry.getObjectEntryFolderId(), _getValues("B"),
				ServiceContextTestUtil.getServiceContext());

			Assert.assertEquals(
				ObjectEntryConstants.TYPE_DRAFT, draftObjectEntry.getType());
			Assert.assertEquals(
				objectEntry.getObjectEntryId(),
				draftObjectEntry.getHeadObjectEntryId());
			Assert.assertEquals("B", _getTextValue(draftObjectEntry));

			draftObjectEntry = _objectEntryLocalService.updateObjectEntry(
				TestPropsValues.getUserId(), objectEntry.getObjectEntryId(),
				objectEntry.getObjectEntryFolderId(), _getValues("C"),
				ServiceContextTestUtil.getServiceContext());

			Assert.assertEquals("C", _getTextValue(draftObjectEntry));
		}

		Assert.assertEquals(
			"A",
			_getTextValue(
				_objectEntryLocalService.getObjectEntry(
					objectEntry.getObjectEntryId())));

		_publishCTCollection();

		Assert.assertEquals(
			"C",
			_getTextValue(
				_objectEntryLocalService.getObjectEntry(
					objectEntry.getObjectEntryId())));
		Assert.assertNull(
			_objectEntryLocalService.fetchObjectEntry(
				draftObjectEntry.getObjectEntryId()));
	}

	@Test
	public void testUpdateObjectEntryWithoutVersioning() throws Exception {
		_objectDefinition = _publishObjectDefinition(false);

		ObjectEntry objectEntry = ObjectEntryTestUtil.addObjectEntry(
			0, _objectDefinition.getObjectDefinitionId(), _getValues("A"));

		try (SafeCloseable safeCloseable =
				CTCollectionThreadLocal.setCTCollectionIdWithSafeCloseable(
					_ctCollection.getCtCollectionId())) {

			_objectEntryLocalService.updateObjectEntry(
				TestPropsValues.getUserId(), objectEntry.getObjectEntryId(),
				objectEntry.getObjectEntryFolderId(), _getValues("B"),
				ServiceContextTestUtil.getServiceContext());
		}

		objectEntry = _objectEntryLocalService.getObjectEntry(
			objectEntry.getObjectEntryId());

		Assert.assertEquals(
			CTCollectionThreadLocal.CT_COLLECTION_ID_PRODUCTION,
			objectEntry.getCtCollectionId());
		Assert.assertEquals("B", _getTextValue(objectEntry));
	}

	private String _getTextValue(ObjectEntry objectEntry) throws Exception {
		Map<String, Serializable> values = _objectEntryLocalService.getValues(
			objectEntry.getObjectEntryId());

		return (String)values.get("textObjectFieldName");
	}

	private Map<String, Serializable> _getValues(String textValue) {
		return HashMapBuilder.<String, Serializable>put(
			"textObjectFieldName", textValue
		).build();
	}

	private void _publishCTCollection() throws Exception {
		CTCollectionServiceUtil.publishCTCollection(
			TestPropsValues.getUserId(), _ctCollection.getCtCollectionId());
	}

	private ObjectDefinition _publishObjectDefinition(
			boolean enableObjectEntryVersioning)
		throws Exception {

		return ObjectDefinitionTestUtil.publishObjectDefinition(
			false, false, enableObjectEntryVersioning,
			Collections.singletonList(
				new TextObjectFieldBuilder(
				).labelMap(
					RandomTestUtil.randomLocaleStringMap()
				).name(
					"textObjectFieldName"
				).build()),
			ObjectDefinitionConstants.SCOPE_COMPANY);
	}

	@DeleteAfterTestRun
	private CTCollection _ctCollection;

	@Inject
	private CTCollectionLocalService _ctCollectionLocalService;

	@DeleteAfterTestRun
	private ObjectDefinition _objectDefinition;

	@Inject
	private ObjectEntryLocalService _objectEntryLocalService;

}