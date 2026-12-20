/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.change.tracking.exception;

import com.liferay.change.tracking.publish.PublishBlocker;
import com.liferay.petra.string.StringBundler;
import com.liferay.portal.kernel.test.util.RandomTestUtil;
import com.liferay.portal.test.rule.LiferayUnitTestRule;

import java.util.Arrays;

import org.junit.Assert;
import org.junit.ClassRule;
import org.junit.Rule;
import org.junit.Test;

/**
 * @author David Truong
 */
public class CTPublishBlockedExceptionTest {

	@ClassRule
	@Rule
	public static final LiferayUnitTestRule liferayUnitTestRule =
		LiferayUnitTestRule.INSTANCE;

	@Test
	public void testGetMessage() {
		String message1 = RandomTestUtil.randomString();
		String message2 = RandomTestUtil.randomString();

		CTPublishBlockedException ctPublishBlockedException =
			new CTPublishBlockedException(
				Arrays.asList(
					_createPublishBlocker(
						message1, PublishBlocker.TYPE_OUT_OF_DATE),
					_createPublishBlocker(
						message2, PublishBlocker.TYPE_MISSING_SERVICE)));

		Assert.assertEquals(
			StringBundler.concat(message1, "; ", message2),
			ctPublishBlockedException.getMessage());
	}

	@Test
	public void testHasPublishBlocker() {
		CTPublishBlockedException ctPublishBlockedException =
			new CTPublishBlockedException(
				Arrays.asList(
					_createPublishBlocker(
						RandomTestUtil.randomString(),
						PublishBlocker.TYPE_UNRESOLVED_CONFLICTS)));

		Assert.assertFalse(
			ctPublishBlockedException.hasPublishBlocker(
				PublishBlocker.TYPE_EMPTY));
		Assert.assertTrue(
			ctPublishBlockedException.hasPublishBlocker(
				PublishBlocker.TYPE_UNRESOLVED_CONFLICTS));
	}

	private PublishBlocker _createPublishBlocker(String message, String type) {
		return new PublishBlocker(
			RandomTestUtil.randomString(), message,
			RandomTestUtil.randomString(), type);
	}

}