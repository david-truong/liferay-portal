/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.journal.internal.upgrade.v4_0_0.test;

import com.liferay.arquillian.extension.junit.bridge.junit.Arquillian;
import com.liferay.change.tracking.model.CTCollection;
import com.liferay.change.tracking.service.CTCollectionLocalService;
import com.liferay.dynamic.data.mapping.test.util.DDMStructureTestUtil;
import com.liferay.journal.constants.JournalFolderConstants;
import com.liferay.journal.model.JournalArticle;
import com.liferay.journal.service.JournalArticleLocalService;
import com.liferay.journal.test.util.JournalTestUtil;
import com.liferay.petra.lang.SafeCloseable;
import com.liferay.portal.events.StartupHelperUtil;
import com.liferay.portal.kernel.cache.CacheRegistryUtil;
import com.liferay.portal.kernel.change.tracking.CTCollectionThreadLocal;
import com.liferay.portal.kernel.dao.db.DB;
import com.liferay.portal.kernel.dao.db.DBInspector;
import com.liferay.portal.kernel.dao.db.DBManagerUtil;
import com.liferay.portal.kernel.dao.jdbc.DataAccess;
import com.liferay.portal.kernel.dao.orm.QueryUtil;
import com.liferay.portal.kernel.model.Group;
import com.liferay.portal.kernel.test.TestInfo;
import com.liferay.portal.kernel.test.rule.AggregateTestRule;
import com.liferay.portal.kernel.test.rule.DeleteAfterTestRun;
import com.liferay.portal.kernel.test.util.GroupTestUtil;
import com.liferay.portal.kernel.test.util.RandomTestUtil;
import com.liferay.portal.kernel.test.util.TestPropsValues;
import com.liferay.portal.kernel.upgrade.UpgradeProcess;
import com.liferay.portal.kernel.util.StringUtil;
import com.liferay.portal.kernel.workflow.WorkflowConstants;
import com.liferay.portal.test.rule.Inject;
import com.liferay.portal.test.rule.LiferayIntegrationTestRule;
import com.liferay.portal.upgrade.registry.UpgradeStepRegistrator;
import com.liferay.portal.upgrade.test.util.UpgradeTestUtil;

import java.io.InputStream;
import java.io.StringReader;

import java.lang.reflect.Method;

import java.sql.Connection;
import java.sql.PreparedStatement;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;

import org.junit.Assert;
import org.junit.ClassRule;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import org.w3c.dom.Document;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import org.xml.sax.InputSource;

/**
 * @author Chaitanya Sammetla
 */
@RunWith(Arquillian.class)
public class JournalArticleDDMFieldsUpgradeProcessTest {

	@ClassRule
	@Rule
	public static final AggregateTestRule aggregateTestRule =
		new LiferayIntegrationTestRule();

	@Test
	@TestInfo("LPD-90349")
	public void testUpgrade() throws Exception {
		UpgradeProcess upgradeProcess = UpgradeTestUtil.getUpgradeStep(
			_upgradeStepRegistrator, _CLASS_NAME);

		Class<?> upgradeProcessClass = upgradeProcess.getClass();

		Method convertFieldNamesMethod = upgradeProcessClass.getDeclaredMethod(
			"_convertFieldNames", String.class);

		convertFieldNamesMethod.setAccessible(true);

		ClassLoader classLoader =
			JournalArticleDDMFieldsUpgradeProcessTest.class.getClassLoader();

		try (InputStream inputStream = classLoader.getResourceAsStream(
				_JOURNAL_ARTICLE_CONTENT_WITH_REPEATABLE_FIELDS_XML)) {

			String result = (String)convertFieldNamesMethod.invoke(
				upgradeProcess, StringUtil.read(inputStream));

			DocumentBuilderFactory documentBuilderFactory =
				DocumentBuilderFactory.newInstance();

			DocumentBuilder documentBuilder =
				documentBuilderFactory.newDocumentBuilder();

			Document document = documentBuilder.parse(
				new InputSource(new StringReader(result)));

			NodeList nodeList = document.getElementsByTagName(
				"dynamic-element");

			Assert.assertEquals(2, nodeList.getLength());

			_assertElement(nodeList.item(0), "TextBox", "first-instance-id");
			_assertElement(nodeList.item(1), "TextBox", "second-instance-id");
		}
	}

	@Test
	public void testUpgradeDraftPublication() throws Exception {
		_testUpgradePublication(WorkflowConstants.STATUS_DRAFT);
	}

	@Test
	public void testUpgradeExpiredPublication() throws Exception {
		_testUpgradePublication(WorkflowConstants.STATUS_EXPIRED);
	}

	@Test
	public void testUpgradeScheduledPublication() throws Exception {
		_testUpgradePublication(WorkflowConstants.STATUS_SCHEDULED);
	}

	private void _assertContent(String expectedValue, long id)
		throws Exception {

		JournalArticle journalArticle =
			_journalArticleLocalService.getJournalArticle(id);

		String content = journalArticle.getContent();

		Assert.assertTrue(
			content, content.contains("[CDATA[" + expectedValue + "]]"));
	}

	private void _assertElement(
		Node node, String expectedName, String expectedInstanceId) {

		NamedNodeMap attributes = node.getAttributes();

		Node nameNode = attributes.getNamedItem("name");

		Assert.assertEquals(expectedName, nameNode.getTextContent());

		Node instanceIdNode = attributes.getNamedItem("instance-id");

		Assert.assertEquals(
			expectedInstanceId, instanceIdNode.getTextContent());
	}

	private void _testUpgradePublication(int status) throws Exception {
		_group = GroupTestUtil.addGroup();

		_ctCollection = _ctCollectionLocalService.addCTCollection(
			null, TestPropsValues.getCompanyId(), TestPropsValues.getUserId(),
			0, RandomTestUtil.randomString(), RandomTestUtil.randomString());

		JournalArticle productionJournalArticle = JournalTestUtil.addArticle(
			_group.getGroupId(),
			JournalFolderConstants.DEFAULT_PARENT_FOLDER_ID);

		JournalArticle publicationJournalArticle = null;

		try (SafeCloseable safeCloseable =
				CTCollectionThreadLocal.setCTCollectionIdWithSafeCloseable(
					_ctCollection.getCtCollectionId())) {

			_journalArticleLocalService.updateJournalArticle(
				_journalArticleLocalService.getJournalArticle(
					productionJournalArticle.getId()));

			publicationJournalArticle = JournalTestUtil.updateArticle(
				productionJournalArticle, RandomTestUtil.randomString());
		}

		_ctCollection.setStatus(status);

		_ctCollection = _ctCollectionLocalService.updateCTCollection(
			_ctCollection);

		DB db = DBManagerUtil.getDB();

		boolean upgrading = StartupHelperUtil.isUpgrading();

		try (Connection connection = DataAccess.getConnection()) {
			db.alterTableAddColumn(
				connection, "JournalArticle", "content", "TEXT null");

			try {
				for (JournalArticle journalArticle :
						_journalArticleLocalService.getJournalArticles(
							QueryUtil.ALL_POS, QueryUtil.ALL_POS)) {

					_updateContent(
						connection, journalArticle.getContent(), 0,
						journalArticle.getId());
				}

				_updateContent(
					connection,
					DDMStructureTestUtil.getSampleStructuredContent(
						"production"),
					0, productionJournalArticle.getId());
				_updateContent(
					connection,
					DDMStructureTestUtil.getSampleStructuredContent(
						"publication"),
					_ctCollection.getCtCollectionId(),
					productionJournalArticle.getId());
				_updateContent(
					connection,
					DDMStructureTestUtil.getSampleStructuredContent(
						"publicationVersion"),
					_ctCollection.getCtCollectionId(),
					publicationJournalArticle.getId());

				UpgradeProcess upgradeProcess = UpgradeTestUtil.getUpgradeStep(
					_upgradeStepRegistrator, _CLASS_NAME);

				StartupHelperUtil.setUpgrading(true);

				upgradeProcess.upgrade();
			}
			finally {
				StartupHelperUtil.setUpgrading(upgrading);

				DBInspector dbInspector = new DBInspector(connection);

				if (dbInspector.hasColumn("JournalArticle", "content")) {
					db.alterTableDropColumn(
						connection, "JournalArticle", "content");
				}

				CacheRegistryUtil.clear();
			}
		}

		_assertContent("production", productionJournalArticle.getId());

		try (SafeCloseable safeCloseable =
				CTCollectionThreadLocal.setCTCollectionIdWithSafeCloseable(
					_ctCollection.getCtCollectionId())) {

			_assertContent("publication", productionJournalArticle.getId());
			_assertContent(
				"publicationVersion", publicationJournalArticle.getId());
		}
	}

	private void _updateContent(
			Connection connection, String content, long ctCollectionId, long id)
		throws Exception {

		try (PreparedStatement preparedStatement = connection.prepareStatement(
				"update JournalArticle set content = ? where ctCollectionId " +
					"= ? and id_ = ?")) {

			preparedStatement.setString(1, content);
			preparedStatement.setLong(2, ctCollectionId);
			preparedStatement.setLong(3, id);

			preparedStatement.executeUpdate();
		}
	}

	private static final String _CLASS_NAME =
		"com.liferay.journal.internal.upgrade.v4_0_0." +
			"JournalArticleDDMFieldsUpgradeProcess";

	private static final String
		_JOURNAL_ARTICLE_CONTENT_WITH_REPEATABLE_FIELDS_XML =
			"com/liferay/journal/internal/upgrade/v4_0_0/test/dependencies" +
				"/journal_article_content_with_repeatable_fields.xml";

	@DeleteAfterTestRun
	private CTCollection _ctCollection;

	@Inject
	private CTCollectionLocalService _ctCollectionLocalService;

	@DeleteAfterTestRun
	private Group _group;

	@Inject
	private JournalArticleLocalService _journalArticleLocalService;

	@Inject(
		filter = "(&(component.name=com.liferay.journal.internal.upgrade.registry.JournalServiceUpgradeStepRegistrator))"
	)
	private UpgradeStepRegistrator _upgradeStepRegistrator;

}