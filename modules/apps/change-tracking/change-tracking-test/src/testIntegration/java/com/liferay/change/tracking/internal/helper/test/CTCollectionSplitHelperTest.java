/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2025-06
 */

package com.liferay.change.tracking.internal.helper.test;

import com.liferay.arquillian.extension.junit.bridge.junit.Arquillian;
import com.liferay.asset.kernel.model.AssetEntry;
import com.liferay.asset.kernel.model.AssetTag;
import com.liferay.asset.kernel.service.AssetEntryLocalService;
import com.liferay.asset.kernel.service.AssetTagLocalService;
import com.liferay.change.tracking.conflict.ConflictInfo;
import com.liferay.change.tracking.exception.CTLocalizedException;
import com.liferay.change.tracking.helper.CTCollectionSplitHelper;
import com.liferay.change.tracking.mapping.CTMappingTableInfo;
import com.liferay.change.tracking.model.CTCollection;
import com.liferay.change.tracking.model.CTEntry;
import com.liferay.change.tracking.service.CTCollectionLocalService;
import com.liferay.change.tracking.service.CTEntryLocalService;
import com.liferay.dynamic.data.mapping.model.DDMStructure;
import com.liferay.journal.constants.JournalFolderConstants;
import com.liferay.journal.model.JournalArticle;
import com.liferay.journal.model.JournalFolder;
import com.liferay.journal.test.util.JournalTestUtil;
import com.liferay.petra.lang.SafeCloseable;
import com.liferay.petra.string.StringBundler;
import com.liferay.portal.kernel.change.tracking.CTCollectionThreadLocal;
import com.liferay.portal.kernel.json.JSONArray;
import com.liferay.portal.kernel.json.JSONFactoryUtil;
import com.liferay.portal.kernel.json.JSONObject;
import com.liferay.portal.kernel.json.JSONUtil;
import com.liferay.portal.kernel.model.Group;
import com.liferay.portal.kernel.service.ClassNameLocalService;
import com.liferay.portal.kernel.service.ServiceContext;
import com.liferay.portal.kernel.test.rule.AggregateTestRule;
import com.liferay.portal.kernel.test.rule.DeleteAfterTestRun;
import com.liferay.portal.kernel.test.util.GroupTestUtil;
import com.liferay.portal.kernel.test.util.RandomTestUtil;
import com.liferay.portal.kernel.test.util.ServiceContextTestUtil;
import com.liferay.portal.kernel.test.util.TestPropsValues;
import com.liferay.portal.kernel.util.StringUtil;
import com.liferay.portal.test.rule.Inject;
import com.liferay.portal.test.rule.LiferayIntegrationTestRule;
import com.liferay.portal.test.rule.PermissionCheckerMethodTestRule;

import java.util.ArrayList;
import java.util.List;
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
public class CTCollectionSplitHelperTest {

	@ClassRule
	@Rule
	public static final AggregateTestRule aggregateTestRule =
		new AggregateTestRule(
			new LiferayIntegrationTestRule(),
			PermissionCheckerMethodTestRule.INSTANCE);

	@Before
	public void setUp() throws Exception {
		_ctCollection = _addCTCollection();

		_group = GroupTestUtil.addGroup();

		_journalArticleClassNameId = _classNameLocalService.getClassNameId(
			JournalArticle.class);
		_journalFolderClassNameId = _classNameLocalService.getClassNameId(
			JournalFolder.class);
	}

	@Test
	public void testGetComponentCTEntriesWithMappingTable() throws Exception {
		String tagName = StringUtil.toLowerCase(RandomTestUtil.randomString());

		ServiceContext serviceContext =
			ServiceContextTestUtil.getServiceContext(_group.getGroupId());

		serviceContext.setAssetTagNames(new String[] {tagName});

		AssetEntry assetEntry = null;
		AssetTag assetTag = null;

		try (SafeCloseable safeCloseable =
				CTCollectionThreadLocal.setCTCollectionIdWithSafeCloseable(
					_ctCollection.getCtCollectionId())) {

			JournalArticle journalArticle = JournalTestUtil.addArticle(
				_group.getGroupId(),
				JournalFolderConstants.DEFAULT_PARENT_FOLDER_ID,
				serviceContext);

			assetEntry = _assetEntryLocalService.getEntry(
				JournalArticle.class.getName(),
				journalArticle.getResourcePrimKey());

			assetTag = _assetTagLocalService.getTag(
				_group.getGroupId(), tagName);

			JournalTestUtil.addFolder(
				_group.getGroupId(), RandomTestUtil.randomString());
		}

		List<List<CTEntry>> componentCTEntriesList =
			_ctCollectionSplitHelper.getComponentCTEntries(
				_ctCollection.getCtCollectionId());

		int componentIndex = _getComponentIndex(
			componentCTEntriesList, AssetEntry.class,
			assetEntry.getEntryId());

		Assert.assertEquals(
			componentIndex,
			_getComponentIndex(
				componentCTEntriesList, AssetTag.class, assetTag.getTagId()));

		JSONArray resultsJSONArray = _split(
			_toGroupJSONObject(componentCTEntriesList.get(componentIndex)));

		CTCollection ctCollection = _getCTCollection(
			resultsJSONArray.getJSONObject(0));

		Assert.assertTrue(
			_hasMappingTableInfo(
				ctCollection.getCtCollectionId(), "AssetEntries_AssetTags"));
		Assert.assertFalse(
			_hasMappingTableInfo(
				_ctCollection.getCtCollectionId(), "AssetEntries_AssetTags"));

		_assertNoUnresolvedConflicts(ctCollection);
		_assertNoUnresolvedConflicts(_ctCollection);
	}

	@Test
	public void testGetComponentCTEntriesWithSharedDescendant()
		throws Exception {

		JournalArticle journalArticle = null;
		JournalFolder journalFolder1 = null;
		JournalFolder journalFolder2 = null;

		try (SafeCloseable safeCloseable =
				CTCollectionThreadLocal.setCTCollectionIdWithSafeCloseable(
					_ctCollection.getCtCollectionId())) {

			journalFolder1 = JournalTestUtil.addFolder(
				_group.getGroupId(), RandomTestUtil.randomString());
			journalFolder2 = JournalTestUtil.addFolder(
				_group.getGroupId(), RandomTestUtil.randomString());

			journalArticle = JournalTestUtil.addArticle(
				_group.getGroupId(), journalFolder1.getFolderId());
		}

		List<List<CTEntry>> componentCTEntriesList =
			_ctCollectionSplitHelper.getComponentCTEntries(
				_ctCollection.getCtCollectionId());

		int componentIndex = _getComponentIndex(
			componentCTEntriesList, JournalArticle.class,
			journalArticle.getId());

		Assert.assertEquals(
			componentIndex,
			_getComponentIndex(
				componentCTEntriesList, JournalFolder.class,
				journalFolder1.getFolderId()));
		Assert.assertEquals(
			componentIndex,
			_getComponentIndex(
				componentCTEntriesList, DDMStructure.class,
				journalArticle.getDDMStructureId()));
		Assert.assertNotEquals(
			componentIndex,
			_getComponentIndex(
				componentCTEntriesList, JournalFolder.class,
				journalFolder2.getFolderId()));
	}

	@Test
	public void testMergeCTCollection() throws Exception {
		try (SafeCloseable safeCloseable =
				CTCollectionThreadLocal.setCTCollectionIdWithSafeCloseable(
					_ctCollection.getCtCollectionId())) {

			JournalFolder journalFolder = JournalTestUtil.addFolder(
				_group.getGroupId(), RandomTestUtil.randomString());

			JournalTestUtil.addArticle(
				_group.getGroupId(), journalFolder.getFolderId());
		}

		int ctEntriesCount = _ctEntryLocalService.getCTCollectionCTEntriesCount(
			_ctCollection.getCtCollectionId());

		Assert.assertTrue(ctEntriesCount > 0);

		CTCollection ctCollection = _addCTCollection();

		_ctCollectionSplitHelper.mergeCTCollection(
			_ctCollection.getCtCollectionId(), ctCollection.getCtCollectionId(),
			true);

		Assert.assertNull(
			_ctCollectionLocalService.fetchCTCollection(
				_ctCollection.getCtCollectionId()));

		_ctCollections.remove(_ctCollection);

		Assert.assertEquals(
			ctEntriesCount,
			_ctEntryLocalService.getCTCollectionCTEntriesCount(
				ctCollection.getCtCollectionId()));

		_assertNoUnresolvedConflicts(ctCollection);
	}

	@Test
	public void testSplitCTCollection() throws Exception {
		JournalFolder journalFolder1 = null;
		JournalFolder journalFolder2 = null;

		try (SafeCloseable safeCloseable =
				CTCollectionThreadLocal.setCTCollectionIdWithSafeCloseable(
					_ctCollection.getCtCollectionId())) {

			journalFolder1 = JournalTestUtil.addFolder(
				_group.getGroupId(), RandomTestUtil.randomString());

			JournalTestUtil.addArticle(
				_group.getGroupId(), journalFolder1.getFolderId());

			journalFolder2 = JournalTestUtil.addFolder(
				_group.getGroupId(), RandomTestUtil.randomString());

			JournalTestUtil.addArticle(
				_group.getGroupId(), journalFolder2.getFolderId());
		}

		List<List<CTEntry>> componentCTEntriesList =
			_ctCollectionSplitHelper.getComponentCTEntries(
				_ctCollection.getCtCollectionId());

		List<CTEntry> ctEntries = componentCTEntriesList.get(
			_getComponentIndex(
				componentCTEntriesList, JournalFolder.class,
				journalFolder1.getFolderId()));

		JSONArray resultsJSONArray = _split(_toGroupJSONObject(ctEntries));

		JSONObject resultJSONObject = resultsJSONArray.getJSONObject(0);

		Assert.assertEquals(
			ctEntries.size(), resultJSONObject.getInt("ctEntriesCount"));

		CTCollection ctCollection = _getCTCollection(resultJSONObject);

		Assert.assertEquals(
			ctEntries.size(),
			_ctEntryLocalService.getCTCollectionCTEntriesCount(
				ctCollection.getCtCollectionId()));

		Assert.assertNotNull(
			_ctEntryLocalService.fetchCTEntry(
				ctCollection.getCtCollectionId(), _journalFolderClassNameId,
				journalFolder1.getFolderId()));
		Assert.assertNotNull(
			_ctEntryLocalService.fetchCTEntry(
				_ctCollection.getCtCollectionId(), _journalFolderClassNameId,
				journalFolder2.getFolderId()));

		_assertNoUnresolvedConflicts(ctCollection);
		_assertNoUnresolvedConflicts(_ctCollection);
	}

	@Test
	public void testSplitCTCollectionWithDependentGroups() throws Exception {
		JournalArticle journalArticle = null;
		JournalFolder journalFolder = null;

		try (SafeCloseable safeCloseable =
				CTCollectionThreadLocal.setCTCollectionIdWithSafeCloseable(
					_ctCollection.getCtCollectionId())) {

			journalFolder = JournalTestUtil.addFolder(
				_group.getGroupId(), RandomTestUtil.randomString());

			journalArticle = JournalTestUtil.addArticle(
				_group.getGroupId(), journalFolder.getFolderId());
		}

		CTEntry journalArticleCTEntry = _ctEntryLocalService.fetchCTEntry(
			_ctCollection.getCtCollectionId(), _journalArticleClassNameId,
			journalArticle.getId());
		CTEntry journalFolderCTEntry = _ctEntryLocalService.fetchCTEntry(
			_ctCollection.getCtCollectionId(), _journalFolderClassNameId,
			journalFolder.getFolderId());

		try {
			_split(
				_toGroupJSONObject(List.of(journalArticleCTEntry)),
				_toGroupJSONObject(List.of(journalFolderCTEntry)));

			Assert.fail();
		}
		catch (CTLocalizedException ctLocalizedException) {
			Assert.assertEquals(
				StringBundler.concat(
					"Unable to split ", _ctCollection.getName(),
					" because two groups contain changes that depend on ",
					"each other"),
				ctLocalizedException.getMessage());
		}

		Assert.assertNotNull(
			_ctEntryLocalService.fetchCTEntry(
				_ctCollection.getCtCollectionId(), _journalArticleClassNameId,
				journalArticle.getId()));
	}

	@Test
	public void testSplitCTCollectionWithFailedGroup() throws Exception {
		List<JournalFolder> journalFolders = new ArrayList<>();

		try (SafeCloseable safeCloseable =
				CTCollectionThreadLocal.setCTCollectionIdWithSafeCloseable(
					_ctCollection.getCtCollectionId())) {

			for (int i = 0; i < 3; i++) {
				JournalFolder journalFolder = JournalTestUtil.addFolder(
					_group.getGroupId(), RandomTestUtil.randomString());

				JournalTestUtil.addArticle(
					_group.getGroupId(), journalFolder.getFolderId());

				journalFolders.add(journalFolder);
			}
		}

		List<List<CTEntry>> componentCTEntriesList =
			_ctCollectionSplitHelper.getComponentCTEntries(
				_ctCollection.getCtCollectionId());

		List<JSONObject> groupJSONObjects = new ArrayList<>();

		for (JournalFolder journalFolder : journalFolders) {
			groupJSONObjects.add(
				_toGroupJSONObject(
					componentCTEntriesList.get(
						_getComponentIndex(
							componentCTEntriesList, JournalFolder.class,
							journalFolder.getFolderId()))));
		}

		JSONObject failedGroupJSONObject = groupJSONObjects.get(1);

		failedGroupJSONObject.put("name", "");

		int ctCollectionsCount =
			_ctCollectionLocalService.getCTCollectionsCount();

		JSONArray resultsJSONArray = _split(
			groupJSONObjects.toArray(new JSONObject[0]));

		JournalFolder journalFolder1 = journalFolders.get(0);
		JournalFolder journalFolder2 = journalFolders.get(1);
		JournalFolder journalFolder3 = journalFolders.get(2);

		Assert.assertEquals(
			ctCollectionsCount + 2,
			_ctCollectionLocalService.getCTCollectionsCount());

		CTCollection ctCollection1 = _getCTCollection(
			resultsJSONArray.getJSONObject(0));

		Assert.assertNotNull(
			_ctEntryLocalService.fetchCTEntry(
				ctCollection1.getCtCollectionId(), _journalFolderClassNameId,
				journalFolder1.getFolderId()));

		_assertNoUnresolvedConflicts(ctCollection1);

		JSONObject failedResultJSONObject = resultsJSONArray.getJSONObject(1);

		Assert.assertEquals(
			"failed", failedResultJSONObject.getString("error"));
		Assert.assertFalse(failedResultJSONObject.has("ctCollectionId"));

		Assert.assertNotNull(
			_ctEntryLocalService.fetchCTEntry(
				_ctCollection.getCtCollectionId(), _journalFolderClassNameId,
				journalFolder2.getFolderId()));

		CTCollection ctCollection3 = _getCTCollection(
			resultsJSONArray.getJSONObject(2));

		Assert.assertNotNull(
			_ctEntryLocalService.fetchCTEntry(
				ctCollection3.getCtCollectionId(), _journalFolderClassNameId,
				journalFolder3.getFolderId()));

		_assertNoUnresolvedConflicts(ctCollection3);
		_assertNoUnresolvedConflicts(_ctCollection);
	}

	private CTCollection _addCTCollection() throws Exception {
		CTCollection ctCollection = _ctCollectionLocalService.addCTCollection(
			null, TestPropsValues.getCompanyId(), TestPropsValues.getUserId(),
			0, RandomTestUtil.randomString(), null);

		_ctCollections.add(ctCollection);

		return ctCollection;
	}

	private void _assertNoUnresolvedConflicts(CTCollection ctCollection)
		throws Exception {

		Map<Long, List<ConflictInfo>> conflictInfosMap =
			_ctCollectionLocalService.checkConflicts(ctCollection);

		for (List<ConflictInfo> conflictInfos : conflictInfosMap.values()) {
			for (ConflictInfo conflictInfo : conflictInfos) {
				Assert.assertTrue(
					conflictInfosMap.toString(), conflictInfo.isResolved());
			}
		}
	}

	private int _getComponentIndex(
		List<List<CTEntry>> componentCTEntriesList, Class<?> clazz,
		long classPK) {

		return _getComponentIndex(
			componentCTEntriesList,
			_classNameLocalService.getClassNameId(clazz), classPK);
	}

	private int _getComponentIndex(
		List<List<CTEntry>> componentCTEntriesList, long classNameId,
		long classPK) {

		for (int i = 0; i < componentCTEntriesList.size(); i++) {
			for (CTEntry ctEntry : componentCTEntriesList.get(i)) {
				if ((ctEntry.getModelClassNameId() == classNameId) &&
					(ctEntry.getModelClassPK() == classPK)) {

					return i;
				}
			}
		}

		Assert.fail(
			StringBundler.concat(
				"No component contains class name ID ", classNameId,
				" and class PK ", classPK));

		return -1;
	}

	private CTCollection _getCTCollection(JSONObject resultJSONObject)
		throws Exception {

		Assert.assertTrue(
			resultJSONObject.toString(),
			resultJSONObject.has("ctCollectionId"));

		CTCollection ctCollection = _ctCollectionLocalService.getCTCollection(
			resultJSONObject.getLong("ctCollectionId"));

		_ctCollections.add(ctCollection);

		return ctCollection;
	}

	private boolean _hasMappingTableInfo(
		long ctCollectionId, String tableName) {
		for (CTMappingTableInfo ctMappingTableInfo :
				_ctCollectionLocalService.getCTMappingTableInfos(
					ctCollectionId)) {

			if (StringUtil.equalsIgnoreCase(
					ctMappingTableInfo.getTableName(), tableName)) {

				return true;
			}
		}

		return false;
	}

	private JSONArray _split(JSONObject... groupJSONObjects) throws Exception {
		return _ctCollectionSplitHelper.splitCTCollection(
			TestPropsValues.getUserId(), _ctCollection.getCtCollectionId(),
			false, JSONUtil.putAll((Object[])groupJSONObjects));
	}

	private JSONObject _toGroupJSONObject(List<CTEntry> ctEntries) {
		JSONArray ctEntryIdsJSONArray = JSONFactoryUtil.createJSONArray();

		for (CTEntry ctEntry : ctEntries) {
			ctEntryIdsJSONArray.put(ctEntry.getCtEntryId());
		}

		return JSONUtil.put(
			"ctEntryIds", ctEntryIdsJSONArray
		).put(
			"description", RandomTestUtil.randomString()
		).put(
			"name", RandomTestUtil.randomString()
		);
	}

	@Inject
	private AssetEntryLocalService _assetEntryLocalService;

	@Inject
	private AssetTagLocalService _assetTagLocalService;

	@Inject
	private ClassNameLocalService _classNameLocalService;

	private CTCollection _ctCollection;

	@Inject
	private CTCollectionLocalService _ctCollectionLocalService;

	@DeleteAfterTestRun
	private final List<CTCollection> _ctCollections = new ArrayList<>();

	@Inject
	private CTCollectionSplitHelper _ctCollectionSplitHelper;

	@Inject
	private CTEntryLocalService _ctEntryLocalService;

	private Group _group;
	private long _journalArticleClassNameId;
	private long _journalFolderClassNameId;

}