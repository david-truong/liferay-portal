/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.source.formatter.check;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.Assert;
import org.junit.Test;

/**
 * @author David Truong
 */
public class JavaUpgradeMissingTestCheckTest {

	@Test
	public void testGetChangedCTTableName() {

		// Local service

		_assertChangedCTTableName(
			"Group_", "_groupLocalService.updateGroup(group);");
		_assertChangedCTTableName(
			"Layout", "_layoutLocalService.\n\tdeleteLayout(plid);");
		_assertChangedCTTableName(
			null, "_companyLocalService.updateCompany(company);");
		_assertChangedCTTableName(
			null, "_layoutLocalService.addLayout(plid);");
		_assertChangedCTTableName(null, "_layoutLocalService.getLayout(plid);");

		// SQL

		_assertChangedCTTableName(
			"Layout", "runSQL(\"delete from Layout where plid = 1\");");
		_assertChangedCTTableName(
			"Layout", "runSQL(\"insert into Layout (plid) values (1)\");");
		_assertChangedCTTableName(
			"Layout",
			"\"update Layout set a = ? where ctCollectionId = ? and b = ?\"");
		_assertChangedCTTableName(
			null, "runSQL(\"update Company set name = 'a'\");");
		_assertChangedCTTableName(null, "\"select plid from Layout\"");
	}

	private void _assertChangedCTTableName(
		String expectedTableName, String content) {

		Assert.assertEquals(
			content, expectedTableName,
			JavaUpgradeMissingTestCheck.getChangedCTTableName(
				content, _primaryKeysMap));
	}

	private static final Map<String, List<String>> _primaryKeysMap =
		new HashMap<String, List<String>>() {
			{
				put("Company", Collections.singletonList("companyId"));
				put("Group_", Arrays.asList("groupId", "ctCollectionId"));
				put("Layout", Arrays.asList("plid", "ctCollectionId"));
			}
		};

}
