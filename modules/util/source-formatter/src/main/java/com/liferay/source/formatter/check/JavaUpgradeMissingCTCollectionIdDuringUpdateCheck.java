/**
 * SPDX-FileCopyrightText: (c) 2024 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.source.formatter.check;

import com.liferay.petra.string.StringBundler;
import com.liferay.portal.kernel.util.StringUtil;
import com.liferay.poshi.core.util.ListUtil;
import com.liferay.source.formatter.SourceFormatterArgs;
import com.liferay.source.formatter.processor.SourceProcessor;
import com.liferay.source.formatter.util.FileUtil;
import com.liferay.source.formatter.util.SourceFormatterUtil;

import java.io.File;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * @author Alan Huang
 */
public class JavaUpgradeMissingCTCollectionIdDuringUpdateCheck
	extends BaseFileCheck {

	@Override
	public boolean isLiferaySourceCheck() {
		return true;
	}

	@Override
	protected String doProcess(
			String fileName, String absolutePath, String content)
		throws Exception {

		if (!absolutePath.contains("/upgrade/") ||
			absolutePath.contains("/test/") ||
			absolutePath.contains("/testIntegration/") ||
			!isUpgradeProcess(absolutePath, content)) {

			return content;
		}

		SourceProcessor sourceProcessor = getSourceProcessor();

		SourceFormatterArgs sourceFormatterArgs =
			sourceProcessor.getSourceFormatterArgs();

		for (String currentBranchRenamedFileName :
				sourceFormatterArgs.getCurrentBranchRenamedFileNames()) {

			if (absolutePath.endsWith(currentBranchRenamedFileName)) {
				return content;
			}
		}

		for (String currentBranchAddedFileName :
				sourceFormatterArgs.getCurrentBranchAddedFileNames()) {

			if (absolutePath.endsWith(currentBranchAddedFileName)) {
				_checkMissingCTCollectionId(fileName, content);

				return content;
			}
		}

		return content;
	}

	/**
	 * Returns the SQL that starts with the string literal at the position. Code
	 * that is concatenated to the string literals is replaced with a
	 * placeholder, and is only included when it refers to the change tracking
	 * collection ID.
	 */
	protected static String getSQL(String content, int start) {
		boolean stringBundler = false;

		int x = start - 1;

		while ((x >= 0) && Character.isWhitespace(content.charAt(x))) {
			x--;
		}

		if ((x >= 0) && (content.charAt(x) == '(') &&
			content.substring(
				0, x
			).endsWith(
				"StringBundler.concat"
			)) {

			stringBundler = true;
		}

		StringBuilder codeSB = new StringBuilder();
		StringBuilder sqlSB = new StringBuilder();

		int level = 0;

		for (int i = start; i < content.length(); i++) {
			char c = content.charAt(i);

			if (c == '"') {
				_appendCode(codeSB, sqlSB);

				i++;

				while ((i < content.length()) && (content.charAt(i) != '"')) {
					if (content.charAt(i) == '\\') {
						i++;
					}

					sqlSB.append(content.charAt(i));

					i++;
				}

				continue;
			}

			if (level == 0) {
				if ((c == ';') || ((c == ',') && !stringBundler)) {
					break;
				}

				if (c == ')') {
					if (!stringBundler) {
						break;
					}

					// There can be more SQL after StringBundler.concat

					stringBundler = false;

					continue;
				}

				if ((c == '+') || (c == ',')) {
					_appendCode(codeSB, sqlSB);

					continue;
				}
			}

			if (c == '(') {
				level++;
			}
			else if (c == ')') {
				level--;
			}

			codeSB.append(c);
		}

		_appendCode(codeSB, sqlSB);

		String sql = sqlSB.toString();

		return sql.replaceAll("\\s+", " ");
	}

	/**
	 * Returns <code>true</code> if the SQL updates or deletes a row by its
	 * primary key without its change tracking collection ID. The same primary
	 * key is used by the row of production and by the rows of publications.
	 */
	protected static boolean isMissingCTCollectionId(
		List<String> primaryKeys, String sql) {

		if (ListUtil.isEmpty(primaryKeys) ||
			!primaryKeys.contains("ctCollectionId")) {

			return false;
		}

		String lowerCaseSQL = StringUtil.toLowerCase(sql);

		int x = lowerCaseSQL.indexOf(" where ");

		if ((x == -1) || lowerCaseSQL.contains("ctcollectionid")) {
			return false;
		}

		String whereClause = sql.substring(x);

		for (String primaryKey : primaryKeys) {
			if (primaryKey.equals("ctCollectionId")) {
				continue;
			}

			Pattern pattern = Pattern.compile(
				"\\b" + primaryKey + "\\s*=\\s*(\\?|\\$\\{)");

			Matcher matcher = pattern.matcher(whereClause);

			if (!matcher.find()) {
				return false;
			}
		}

		return true;
	}

	private static void _appendCode(
		StringBuilder codeSB, StringBuilder sqlSB) {

		String code = StringUtil.trim(codeSB.toString());

		codeSB.setLength(0);

		if (code.isEmpty()) {
			return;
		}

		String lowerCaseCode = StringUtil.toLowerCase(code);

		if (lowerCaseCode.contains("ctcollectionid")) {
			sqlSB.append("${ctCollectionId}");
		}
		else {
			sqlSB.append("${code}");
		}
	}

	private void _checkMissingCTCollectionId(String fileName, String content)
		throws Exception {

		Matcher matcher = _sqlPattern.matcher(content);

		while (matcher.find()) {
			String tableName = matcher.group(2);

			if (isMissingCTCollectionId(
					_getPrimaryKeys(tableName),
					getSQL(content, matcher.start()))) {

				addMessage(
					fileName,
					StringBundler.concat(
						"Missing \"ctCollectionId\" in where clause during ",
						matcher.group(1), " of change tracked table \"",
						tableName, "\""),
					getLineNumber(content, matcher.start()));
			}
		}
	}

	private synchronized List<String> _getPrimaryKeys(String tableName)
		throws Exception {

		if (_primaryKeysMap != null) {
			return _primaryKeysMap.get(tableName);
		}

		_primaryKeysMap = new HashMap<>();

		File portalDir = getPortalDir();

		List<String> fileNames = SourceFormatterUtil.scanForFileNames(
			portalDir.getCanonicalPath(),
			new String[] {
				"**/*-service/src/main/resources/META-INF/sql/tables.sql"
			});

		fileNames.add(portalDir + "/sql/portal-tables.sql");

		for (String fileName : fileNames) {
			String content = FileUtil.read(new File(fileName));

			Matcher matcher = _createTablePattern.matcher(content);

			while (matcher.find()) {
				int x = matcher.end();

				while (true) {
					x = content.indexOf(");", x + 1);

					if (x == -1) {
						break;
					}

					String tableContent = content.substring(
						matcher.start(), x + 2);

					if (getLevel(tableContent) == 0) {
						_primaryKeysMap.put(
							matcher.group(1), getPrimaryKeys(tableContent));

						break;
					}
				}
			}
		}

		return _primaryKeysMap.get(tableName);
	}

	private static final Pattern _createTablePattern = Pattern.compile(
		"create table (\\w+) \\(");
	private static final Pattern _sqlPattern = Pattern.compile(
		"\"(delete|update)(?: from)? (\\w+)\\b");

	private Map<String, List<String>> _primaryKeysMap;

}