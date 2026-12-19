/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.portal.cache.internal.dao.orm;

import com.liferay.petra.lang.SafeCloseable;
import com.liferay.portal.kernel.cache.MultiVMPool;
import com.liferay.portal.kernel.cache.PortalCache;
import com.liferay.portal.kernel.change.tracking.CTCollectionThreadLocal;
import com.liferay.portal.kernel.test.util.RandomTestUtil;
import com.liferay.portal.test.rule.LiferayUnitTestRule;

import java.io.Serializable;

import org.junit.Assert;
import org.junit.ClassRule;
import org.junit.Rule;
import org.junit.Test;

import org.mockito.Mockito;

/**
 * @author David Truong
 */
public class CTAwarePortalCacheTest {

	@ClassRule
	@Rule
	public static final LiferayUnitTestRule liferayUnitTestRule =
		LiferayUnitTestRule.INSTANCE;

	@Test
	public void testRemoveCTPortalCache() {
		MultiVMPool multiVMPool = Mockito.mock(MultiVMPool.class);

		Mockito.when(
			multiVMPool.getPortalCache(
				Mockito.anyString(), Mockito.anyBoolean(), Mockito.anyBoolean())
		).thenAnswer(
			invocationOnMock -> _createPortalCache(
				invocationOnMock.getArgument(0))
		);

		String portalCacheName = RandomTestUtil.randomString();

		CTAwarePortalCache ctAwarePortalCache = new CTAwarePortalCache(
			multiVMPool, portalCacheName, false, false);

		long ctCollectionId = RandomTestUtil.randomLong();

		PortalCache<Serializable, Serializable> ctPortalCache = null;

		try (SafeCloseable safeCloseable =
				CTCollectionThreadLocal.setCTCollectionIdWithSafeCloseable(
					ctCollectionId)) {

			ctPortalCache = ctAwarePortalCache.getCTPortalCache();
		}

		Assert.assertNotSame(
			ctAwarePortalCache.getProductionPortalCache(), ctPortalCache);

		ctAwarePortalCache.removeCTPortalCache(RandomTestUtil.randomLong());

		Mockito.verify(
			multiVMPool, Mockito.never()
		).removePortalCache(
			Mockito.anyString()
		);

		ctAwarePortalCache.removeCTPortalCache(ctCollectionId);

		Mockito.verify(
			multiVMPool
		).removePortalCache(
			portalCacheName + ".CT#" + ctCollectionId
		);

		ctAwarePortalCache.removeCTPortalCache(ctCollectionId);

		Mockito.verify(
			multiVMPool
		).removePortalCache(
			Mockito.anyString()
		);

		try (SafeCloseable safeCloseable =
				CTCollectionThreadLocal.setCTCollectionIdWithSafeCloseable(
					ctCollectionId)) {

			Assert.assertNotSame(
				ctPortalCache, ctAwarePortalCache.getCTPortalCache());
		}
	}

	private PortalCache<Serializable, Serializable> _createPortalCache(
		String portalCacheName) {

		PortalCache<Serializable, Serializable> portalCache = Mockito.mock(
			PortalCache.class);

		Mockito.when(
			portalCache.getPortalCacheName()
		).thenReturn(
			portalCacheName
		);

		return portalCache;
	}

}
