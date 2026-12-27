/**
 * SPDX-FileCopyrightText: (c) 2024 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.source.formatter.check;

import com.liferay.petra.string.StringBundler;
import com.liferay.petra.string.StringUtil;
import com.liferay.source.formatter.check.util.JavaSourceUtil;
import com.liferay.source.formatter.check.util.SourceUtil;
import com.liferay.source.formatter.util.FileUtil;

import java.io.File;

import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * @author Alan Huang
 */
public class JavaUpgradeMissingTestCheck extends BaseJavaUpgradeProcessCheck {

	@Override
	public boolean isLiferaySourceCheck() {
		return true;
	}

	@Override
	protected String doProcess(
			String fileName, String absolutePath, String content)
		throws Exception {

		if (!isModulesFile(absolutePath) && !isPortalSource()) {
			return content;
		}

		String className = JavaSourceUtil.getClassName(fileName);

		if (!className.startsWith("Base") &&
			isCurrentBranchAddedUpgradeProcess(absolutePath, content)) {

			_checkMissingTestFile(fileName, absolutePath, content, className);
		}

		return content;
	}

	/**
	 * Returns the name of a change tracked table that is changed by the content
	 * of an upgrade process, either with SQL or with a local service, or
	 * <code>null</code> if there is none.
	 */
	protected static String getChangedCTTableName(
		String content, Map<String, List<String>> primaryKeysMap) {

		Matcher matcher = _sqlPattern.matcher(content);

		while (matcher.find()) {
			String tableName = matcher.group(1);

			if (_isChangeTracked(primaryKeysMap.get(tableName))) {
				return tableName;
			}
		}

		matcher = _localServicePattern.matcher(content);

		while (matcher.find()) {
			String entityName = matcher.group(1);

			for (Map.Entry<String, List<String>> entry :
					primaryKeysMap.entrySet()) {

				String tableName = entry.getKey();

				if (_isChangeTracked(entry.getValue()) &&
					(tableName.equalsIgnoreCase(entityName) ||
					 tableName.equalsIgnoreCase(entityName + "_"))) {

					return tableName;
				}
			}
		}

		return null;
	}

	private static boolean _isChangeTracked(List<String> primaryKeys) {
		if ((primaryKeys != null) && primaryKeys.contains("ctCollectionId")) {
			return true;
		}

		return false;
	}

	private void _checkMissingCTTest(
			String fileName, String content, String className, File testFile)
		throws Exception {

		String tableName = getChangedCTTableName(content, getPrimaryKeysMap());

		if (tableName == null) {
			return;
		}

		// The publication test can be a separate class in the same package

		Pattern pattern = Pattern.compile("\\b" + className + "(Test)?\\b");

		File dir = testFile.getParentFile();

		for (File file : dir.listFiles()) {
			String name = file.getName();

			if (!name.endsWith(".java")) {
				continue;
			}

			String testContent = FileUtil.read(file);

			if (!testContent.contains("extends BaseCTUpgradeProcessTestCase")) {
				continue;
			}

			Matcher matcher = pattern.matcher(testContent);

			if (matcher.find()) {
				return;
			}
		}

		addMessage(
			fileName,
			StringBundler.concat(
				"Add a test for \"", className, "\" that extends ",
				"\"BaseCTUpgradeProcessTestCase\", because it changes the ",
				"change tracked table \"", tableName, "\""));
	}

	private void _checkMissingTestFile(
			String fileName, String absolutePath, String content,
			String className)
		throws Exception {

		String expectedTestClassName = StringBundler.concat(
			JavaSourceUtil.getPackageName(content), ".test.", className,
			"Test");

		expectedTestClassName = StringUtil.replace(
			expectedTestClassName, "kernel.upgrade.data.cleanup.test",
			"upgrade.data.cleanup.test");
		expectedTestClassName = StringUtil.replace(
			expectedTestClassName, "kernel.upgrade.test", "upgrade.test");

		File file = JavaSourceUtil.getJavaFile(
			expectedTestClassName, SourceUtil.getRootDirName(absolutePath),
			getBundleSymbolicNamesMap(absolutePath));

		if ((file == null) || !file.exists()) {
			addMessage(
				fileName,
				"Test class \"" + expectedTestClassName + "\" does not exist");

			return;
		}

		_checkMissingCTTest(fileName, content, className, file);
	}

	private static final Pattern _localServicePattern = Pattern.compile(
		"\\b_(\\w+)LocalService\\s*\\.\\s*(?:delete|move|update)\\w*\\(");
	private static final Pattern _sqlPattern = Pattern.compile(
		"\"(?:delete from|insert into|update) (\\w+)\\b");

}