/**
 * SPDX-FileCopyrightText: (c) 2024 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.change.tracking.test.util;

import com.liferay.change.tracking.model.CTCollection;
import com.liferay.change.tracking.model.CTEntry;
import com.liferay.change.tracking.service.CTCollectionService;
import com.liferay.change.tracking.service.CTEntryLocalService;
import com.liferay.petra.lang.SafeCloseable;
import com.liferay.petra.string.StringBundler;
import com.liferay.portal.kernel.change.tracking.CTCollectionThreadLocal;
import com.liferay.portal.kernel.model.change.tracking.CTModel;
import com.liferay.portal.kernel.service.ClassNameLocalService;
import com.liferay.portal.kernel.service.change.tracking.CTService;
import com.liferay.portal.kernel.service.persistence.change.tracking.CTPersistence;
import com.liferay.portal.kernel.test.util.RandomTestUtil;
import com.liferay.portal.test.rule.Inject;

import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

import org.junit.Assert;
import org.junit.Test;

/**
 * @author David Truong
 */
public abstract class BaseCTUpgradeProcessTestCase {

	@Test
	public void testMissingCtCollectionId() throws Exception {
		CTCollection ctCollection = _ctCollectionService.addCTCollection(
			null, 0, RandomTestUtil.randomString(),
			RandomTestUtil.randomString());

		CTModel<?> productionCTModel = addCTModel();

		CTModel<?> addedCTModel = null;
		CTModel<?> publicationCTModel = (CTModel<?>)productionCTModel.clone();

		try (SafeCloseable safeCloseable =
				CTCollectionThreadLocal.setCTCollectionIdWithSafeCloseable(
					ctCollection.getCtCollectionId())) {

			publicationCTModel = updateCTModel(publicationCTModel);

			addedCTModel = addPublicationCTModel();
		}

		long ctCollectionId = ctCollection.getCtCollectionId();

		CTEntry publicationCTEntry = _fetchCTEntry(
			ctCollectionId, publicationCTModel);
		CTEntry addedCTEntry = _fetchCTEntry(ctCollectionId, addedCTModel);

		Map<String, Object> productionModelAttributes =
			productionCTModel.getModelAttributes();

		Map<String, Object> publicationModelAttributes =
			publicationCTModel.getModelAttributes();

		Map<String, Boolean> modelAttributeDiffs = new HashMap<>();

		for (Map.Entry<String, Object> productionEntry :
				productionModelAttributes.entrySet()) {

			Object publicationValue = publicationModelAttributes.get(
				productionEntry.getKey());

			modelAttributeDiffs.put(
				productionEntry.getKey(),
				_equals(productionEntry.getValue(), publicationValue));
		}

		runUpgrade();

		CTService<?> ctService = getCTService();

		CTPersistence<?> ctPersistence = ctService.getCTPersistence();

		ctPersistence.clearCache(
			Collections.singleton(productionCTModel.getPrimaryKey()));

		productionCTModel = fetchCTModel(productionCTModel.getPrimaryKey());

		try (SafeCloseable safeCloseable =
				CTCollectionThreadLocal.setCTCollectionIdWithSafeCloseable(
					ctCollection.getCtCollectionId())) {

			publicationCTModel = fetchCTModel(
				publicationCTModel.getPrimaryKey());
		}

		Assert.assertNotNull(
			"The upgrade removed the production row", productionCTModel);
		Assert.assertNotNull(
			"The upgrade removed the publication row", publicationCTModel);

		_assertCTEntry(ctCollectionId, publicationCTEntry, publicationCTModel);

		productionModelAttributes = productionCTModel.getModelAttributes();

		publicationModelAttributes = publicationCTModel.getModelAttributes();

		for (Map.Entry<String, Object> entry :
				productionModelAttributes.entrySet()) {

			Object publicationValue = publicationModelAttributes.get(
				entry.getKey());

			Assert.assertEquals(
				StringBundler.concat(
					"Attribute ", entry.getKey(), " is ", entry.getValue(),
					" in production and ", publicationValue,
					" in the publication"),
				modelAttributeDiffs.get(entry.getKey()),
				_equals(entry.getValue(), publicationValue));
		}

		assertUpgrade(productionCTModel, publicationCTModel);

		if (addedCTModel != null) {
			_assertAddedCTModel(addedCTEntry, addedCTModel, ctCollectionId);
		}

		_ctCollectionService.deleteCTCollection(ctCollection);

		deleteCTModel(productionCTModel.getPrimaryKey());
	}

	protected abstract CTModel<?> addCTModel() throws Exception;

	/**
	 * Adds a model that only exists in the publication. Override this to verify
	 * that the upgrade keeps it out of production. The method is called inside
	 * of the publication.
	 */
	protected CTModel<?> addPublicationCTModel() throws Exception {
		return null;
	}

	/**
	 * Override this to verify the upgraded values. By default, the test only
	 * verifies that attributes that were different are still different, which
	 * does not find an upgrade that skips publications.
	 */
	protected void assertUpgrade(
			CTModel<?> productionCTModel, CTModel<?> publicationCTModel)
		throws Exception {
	}

	protected void deleteCTModel(long primaryKey) throws Exception {
		CTService<?> ctService = getCTService();

		ctService.updateWithUnsafeFunction(
			ctPersistence -> ctPersistence.remove(primaryKey));
	}

	protected CTModel<?> fetchCTModel(long primaryKey) throws Exception {
		CTService<?> ctService = getCTService();

		return ctService.updateWithUnsafeFunction(
			ctPersistence -> ctPersistence.fetchByPrimaryKey(primaryKey));
	}

	protected abstract CTService<?> getCTService();

	protected abstract void runUpgrade() throws Exception;

	protected abstract CTModel<?> updateCTModel(CTModel<?> ctModel)
		throws Exception;

	private void _assertAddedCTModel(
			CTEntry addedCTEntry, CTModel<?> addedCTModel, long ctCollectionId)
		throws Exception {

		long primaryKey = addedCTModel.getPrimaryKey();

		CTService<?> ctService = getCTService();

		CTPersistence<?> ctPersistence = ctService.getCTPersistence();

		ctPersistence.clearCache(Collections.singleton(primaryKey));

		Assert.assertNull(
			"The upgrade added a publication row to production",
			fetchCTModel(primaryKey));

		try (SafeCloseable safeCloseable =
				CTCollectionThreadLocal.setCTCollectionIdWithSafeCloseable(
					ctCollectionId)) {

			Assert.assertNotNull(
				"The upgrade removed a row that was added in the publication",
				fetchCTModel(primaryKey));
		}

		_assertCTEntry(ctCollectionId, addedCTEntry, addedCTModel);
	}

	private void _assertCTEntry(
		long ctCollectionId, CTEntry expectedCTEntry, CTModel<?> ctModel) {

		if (expectedCTEntry == null) {
			return;
		}

		CTEntry ctEntry = _fetchCTEntry(ctCollectionId, ctModel);

		Assert.assertNotNull(
			"The upgrade removed the change tracking entry", ctEntry);
		Assert.assertEquals(
			expectedCTEntry.getChangeType(), ctEntry.getChangeType());
	}

	private boolean _equals(Object value1, Object value2) {
		if ((value1 instanceof Date) && (value2 instanceof Date)) {
			Date date1 = (Date)value1;
			Date date2 = (Date)value2;

			if (date1.getTime() == date2.getTime()) {
				return true;
			}

			return false;
		}

		return Objects.equals(value1, value2);
	}

	private CTEntry _fetchCTEntry(long ctCollectionId, CTModel<?> ctModel) {
		if (ctModel == null) {
			return null;
		}

		return _ctEntryLocalService.fetchCTEntry(
			ctCollectionId,
			_classNameLocalService.getClassNameId(ctModel.getModelClass()),
			ctModel.getPrimaryKey());
	}

	@Inject
	private ClassNameLocalService _classNameLocalService;

	@Inject
	private CTCollectionService _ctCollectionService;

	@Inject
	private CTEntryLocalService _ctEntryLocalService;

}