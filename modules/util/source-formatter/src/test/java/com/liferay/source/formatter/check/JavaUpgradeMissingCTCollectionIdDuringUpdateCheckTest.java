/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.source.formatter.check;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.Assert;
import org.junit.Test;

/**
 * @author David Truong
 */
public class JavaUpgradeMissingCTCollectionIdDuringUpdateCheckTest {

	@Test
	public void testGetSQL() {
		_assertSQL(
			"update Layout set name = ? where plid = ?",
			"String sql = \"update Layout set name = ? \" +\n\t\"where plid " +
				"= ?\";\nlong ctCollectionId = 0;");
		_assertSQL(
			"update Layout set name = ? where plid = ?",
			"processConcurrently(\"select plid from Layout\",\n\t\"update " +
				"Layout set name = ? where plid = ?\",\n\tresultSet -> " +
					"resultSet.getLong(\"ctCollectionId\"));");
		_assertSQL(
			"update Layout set name = ? where plid = ${code} and hidden = 1",
			"runSQL(StringBundler.concat(\n\t\"update Layout set name = ? \"," +
				"\n\t\"where plid = \", getPlid(1, 2), \" and hidden = 1\"));");
		_assertSQL(
			"update Layout set name = ? where plid = ?${ctCollectionId}",
			"String sql = \"update Layout set name = ? where plid = ?\" + " +
				"_getCTCollectionIdSQL(true);");
	}

	@Test
	public void testIsMissingCTCollectionId() {

		// Primary key

		_assertMissing(true, "update Layout set name = ? where plid = ?");
		_assertMissing(true, "delete from Layout where plid = ${code}");
		_assertMissing(
			true, "update Layout set name = ? where Layout.plid = ? and a = 1");

		// Change tracking collection ID

		_assertMissing(
			false,
			"update Layout set name = ? where ctCollectionId = ? and plid = ?");
		_assertMissing(
			false,
			"update Layout set name = ? where plid = ?${ctCollectionId}");

		// Same change in every row

		_assertMissing(false, "update Layout set hidden = 0");
		_assertMissing(false, "update Layout set hidden = 0 where groupId = ?");
		_assertMissing(
			false,
			"delete from Layout where plid in (select classPK from Other)");

		// Composite primary key

		List<String> primaryKeys = Arrays.asList(
			"companyId", "ctCollectionId", "layoutId");

		Assert.assertFalse(
			JavaUpgradeMissingCTCollectionIdDuringUpdateCheck.
				isMissingCTCollectionId(
					primaryKeys, "delete from A where companyId = ?"));
		Assert.assertTrue(
			JavaUpgradeMissingCTCollectionIdDuringUpdateCheck.
				isMissingCTCollectionId(
					primaryKeys,
					"delete from A where companyId = ? and layoutId = ?"));

		// Not change tracked

		String sql = "update Company set name = ? where companyId = ?";

		Assert.assertFalse(
			JavaUpgradeMissingCTCollectionIdDuringUpdateCheck.
				isMissingCTCollectionId(
					Collections.singletonList("companyId"), sql));
		Assert.assertFalse(
			JavaUpgradeMissingCTCollectionIdDuringUpdateCheck.
				isMissingCTCollectionId(null, sql));
	}

	private void _assertMissing(boolean expected, String sql) {
		Assert.assertEquals(
			sql, expected,
			JavaUpgradeMissingCTCollectionIdDuringUpdateCheck.
				isMissingCTCollectionId(
					Arrays.asList("plid", "ctCollectionId"), sql));
	}

	private void _assertSQL(String expectedSQL, String content) {
		Assert.assertEquals(
			expectedSQL,
			JavaUpgradeMissingCTCollectionIdDuringUpdateCheck.getSQL(
				content, content.indexOf("\"update ")));
	}

}
