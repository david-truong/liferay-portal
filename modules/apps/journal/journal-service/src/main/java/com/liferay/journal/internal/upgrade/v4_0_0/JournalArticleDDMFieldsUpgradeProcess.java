/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.journal.internal.upgrade.v4_0_0;

import com.liferay.change.tracking.model.CTCollection;
import com.liferay.change.tracking.service.CTCollectionLocalService;
import com.liferay.dynamic.data.mapping.model.DDMStructure;
import com.liferay.dynamic.data.mapping.service.DDMFieldLocalService;
import com.liferay.dynamic.data.mapping.service.DDMStructureLocalService;
import com.liferay.dynamic.data.mapping.storage.DDMFormValues;
import com.liferay.dynamic.data.mapping.util.FieldsToDDMFormValuesConverter;
import com.liferay.journal.model.JournalArticle;
import com.liferay.journal.util.JournalConverter;
import com.liferay.petra.lang.SafeCloseable;
import com.liferay.petra.string.StringBundler;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.kernel.change.tracking.CTCollectionThreadLocal;
import com.liferay.portal.kernel.log.Log;
import com.liferay.portal.kernel.log.LogFactoryUtil;
import com.liferay.portal.kernel.security.xml.SecureXMLFactoryProviderUtil;
import com.liferay.portal.kernel.service.ClassNameLocalService;
import com.liferay.portal.kernel.service.CompanyLocalService;
import com.liferay.portal.kernel.upgrade.UpgradeProcess;
import com.liferay.portal.kernel.upgrade.UpgradeProcessFactory;
import com.liferay.portal.kernel.upgrade.UpgradeStep;
import com.liferay.portal.kernel.util.Portal;
import com.liferay.portal.kernel.workflow.WorkflowConstants;

import java.io.StringReader;
import java.io.StringWriter;

import java.sql.PreparedStatement;
import java.sql.ResultSet;

import java.util.ArrayList;
import java.util.List;

import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;

import org.w3c.dom.Document;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import org.xml.sax.InputSource;

/**
 * @author Preston Crary
 */
public class JournalArticleDDMFieldsUpgradeProcess extends UpgradeProcess {

	public JournalArticleDDMFieldsUpgradeProcess(
		ClassNameLocalService classNameLocalService,
		CompanyLocalService companyLocalService,
		CTCollectionLocalService ctCollectionLocalService,
		DDMFieldLocalService ddmFieldLocalService,
		DDMStructureLocalService ddmStructureLocalService,
		FieldsToDDMFormValuesConverter fieldsToDDMFormValuesConverter,
		JournalConverter journalConverter, Portal portal) {

		_classNameLocalService = classNameLocalService;
		_companyLocalService = companyLocalService;
		_ctCollectionLocalService = ctCollectionLocalService;
		_ddmFieldLocalService = ddmFieldLocalService;
		_ddmStructureLocalService = ddmStructureLocalService;
		_fieldsToDDMFormValuesConverter = fieldsToDDMFormValuesConverter;
		_journalConverter = journalConverter;
		_portal = portal;
	}

	@Override
	protected void doUpgrade() throws Exception {
		long classNameId = _classNameLocalService.getClassNameId(
			JournalArticle.class);

		_companyLocalService.forEachCompanyId(
			companyId -> {

				// Upgrade production first so that the publications reuse the
				// dynamic data mapping fields of production

				_upgradeJournalArticles(classNameId, companyId, 0);

				for (long ctCollectionId : _getCTCollectionIds(companyId)) {
					_upgradeJournalArticles(
						classNameId, companyId, ctCollectionId);
				}
			});
	}

	@Override
	protected UpgradeStep[] getPostUpgradeSteps() {
		return new UpgradeStep[] {
			UpgradeProcessFactory.dropColumns("JournalArticle", "content")
		};
	}

	private String _convertFieldNames(String content) throws Exception {
		TransformerFactory transformerFactory =
			TransformerFactory.newInstance();

		Transformer transformer = transformerFactory.newTransformer();

		Document document =
			SecureXMLFactoryProviderUtil.newDocumentBuilderFactory(
			).newDocumentBuilder(
			).parse(
				new InputSource(new StringReader(content))
			);

		NodeList nodeList = document.getElementsByTagName("dynamic-element");

		for (int i = 0; i < nodeList.getLength(); i++) {
			Node node = nodeList.item(i);

			NamedNodeMap namedNodeMap = node.getAttributes();

			Node nameNode = namedNodeMap.getNamedItem("name");

			String textContent = nameNode.getTextContent();

			nameNode.setTextContent(
				textContent.replaceAll(StringPool.MINUS, StringPool.BLANK));
		}

		StringWriter stringWriter = new StringWriter();

		transformer.transform(
			new DOMSource(document), new StreamResult(stringWriter));

		StringBuffer stringBuffer = stringWriter.getBuffer();

		return stringBuffer.toString();
	}

	private List<Long> _getCTCollectionIds(long companyId) throws Exception {
		List<Long> ctCollectionIds = new ArrayList<>();

		try (PreparedStatement preparedStatement = connection.prepareStatement(
				"select distinct ctCollectionId from JournalArticle where " +
					"companyId = ? and ctCollectionId != 0")) {

			preparedStatement.setLong(1, companyId);

			try (ResultSet resultSet = preparedStatement.executeQuery()) {
				while (resultSet.next()) {
					long ctCollectionId = resultSet.getLong("ctCollectionId");

					CTCollection ctCollection =
						_ctCollectionLocalService.fetchCTCollection(
							ctCollectionId);

					if (ctCollection == null) {
						continue;
					}

					if (ctCollection.isReadOnly()) {
						if ((ctCollection.getStatus() !=
								WorkflowConstants.STATUS_APPROVED) &&
							_log.isWarnEnabled()) {

							_log.warn(
								StringBundler.concat(
									"Unable to upgrade the content of the web ",
									"content articles in publication ",
									ctCollectionId, " because it is read ",
									"only"));
						}

						continue;
					}

					ctCollectionIds.add(ctCollectionId);
				}
			}
		}

		return ctCollectionIds;
	}

	private void _upgradeJournalArticles(
			long classNameId, long companyId, long ctCollectionId)
		throws Exception {

		processConcurrently(
			StringBundler.concat(
				"select id_, groupId, content, DDMStructureKey from ",
				"JournalArticle where companyId = ", companyId,
				" and ctCollectionId = ", ctCollectionId),
			resultSet -> new Object[] {
				resultSet.getLong("id_"), resultSet.getLong("groupId"),
				resultSet.getString("content"),
				resultSet.getString("DDMStructureKey")
			},
			values -> {
				try (SafeCloseable safeCloseable =
						CTCollectionThreadLocal.
							setCTCollectionIdWithSafeCloseable(
								ctCollectionId)) {

					long groupId = (Long)values[1];
					String ddmStructureKey = (String)values[3];

					DDMStructure ddmStructure =
						_ddmStructureLocalService.getStructure(
							_portal.getSiteGroupId(groupId), classNameId,
							ddmStructureKey, true);

					String content = (String)values[2];

					DDMFormValues ddmFormValues =
						_fieldsToDDMFormValuesConverter.convert(
							ddmStructure,
							_journalConverter.getDDMFields(
								ddmStructure, _convertFieldNames(content)));

					long id = (Long)values[0];

					_ddmFieldLocalService.updateDDMFormValues(
						ddmStructure.getStructureId(), id, ddmFormValues);
				}
			},
			StringBundler.concat(
				"Unable to upgrade journal article dynamic data mapping ",
				"fields for company ", companyId, " and publication ",
				ctCollectionId));
	}

	private static final Log _log = LogFactoryUtil.getLog(
		JournalArticleDDMFieldsUpgradeProcess.class);

	private final ClassNameLocalService _classNameLocalService;
	private final CompanyLocalService _companyLocalService;
	private final CTCollectionLocalService _ctCollectionLocalService;
	private final DDMFieldLocalService _ddmFieldLocalService;
	private final DDMStructureLocalService _ddmStructureLocalService;
	private final FieldsToDDMFormValuesConverter
		_fieldsToDDMFormValuesConverter;
	private final JournalConverter _journalConverter;
	private final Portal _portal;

}