/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.portal.kernel.service.persistence.impl;

import com.liferay.petra.lang.SafeCloseable;
import com.liferay.portal.kernel.change.tracking.CTCollectionThreadLocal;
import com.liferay.portal.kernel.dao.orm.FinderCache;
import com.liferay.portal.kernel.dao.orm.FinderPath;
import com.liferay.portal.kernel.dao.orm.Query;
import com.liferay.portal.kernel.dao.orm.Session;
import com.liferay.portal.kernel.exception.NoSuchModelException;
import com.liferay.portal.kernel.model.BaseModel;
import com.liferay.portal.kernel.test.util.RandomTestUtil;
import com.liferay.portal.kernel.util.ProxyUtil;

import java.util.Collections;

import org.junit.Assert;
import org.junit.Test;

import org.mockito.Mockito;

/**
 * @author David Truong
 */
public class UniquePersistenceFinderTest {

	@Test
	public void testFetch() {

		// Production

		FinderCache finderCache = Mockito.mock(FinderCache.class);

		try (SafeCloseable safeCloseable =
				CTCollectionThreadLocal.setProductionModeWithSafeCloseable()) {

			Assert.assertSame(
				_TEST_MODEL,
				_uniquePersistenceFinder.fetch(
					finderCache, new Object[] {RandomTestUtil.randomLong()},
					true));
		}

		Mockito.verify(
			finderCache, Mockito.never()
		).putResult(
			Mockito.any(FinderPath.class), Mockito.any(Object[].class),
			Mockito.any()
		);

		// Publication

		try (SafeCloseable safeCloseable =
				CTCollectionThreadLocal.setCTCollectionIdWithSafeCloseable(
					RandomTestUtil.randomLong())) {

			Assert.assertSame(
				_TEST_MODEL,
				_uniquePersistenceFinder.fetch(
					finderCache, new Object[] {RandomTestUtil.randomLong()},
					true));
		}

		Mockito.verify(
			finderCache
		).putResult(
			Mockito.eq(_FETCH_PATH), Mockito.any(Object[].class),
			Mockito.eq(_TEST_MODEL)
		);

		// Publication without the finder cache

		Mockito.clearInvocations(finderCache);

		try (SafeCloseable safeCloseable =
				CTCollectionThreadLocal.setCTCollectionIdWithSafeCloseable(
					RandomTestUtil.randomLong())) {

			Assert.assertSame(
				_TEST_MODEL,
				_uniquePersistenceFinder.fetch(
					finderCache, new Object[] {RandomTestUtil.randomLong()},
					false));
		}

		Mockito.verifyNoInteractions(finderCache);
	}

	private static final FinderPath _FETCH_PATH = new FinderPath(
		"TestModel", "fetchByCol", new String[] {Long.class.getName()},
		new String[] {"col"}, true);

	private static final TestModel _TEST_MODEL =
		(TestModel)ProxyUtil.newProxyInstance(
			UniquePersistenceFinderTest.class.getClassLoader(),
			new Class<?>[] {TestModel.class}, (proxy, method, args) -> null);

	private final UniquePersistenceFinder<TestModel, NoSuchModelException>
		_uniquePersistenceFinder = new UniquePersistenceFinder<>(
			new BasePersistenceImpl<TestModel, NoSuchModelException>() {

				@Override
				public void cacheResult(TestModel testModel) {
				}

				@Override
				public void closeSession(Session session) {
				}

				@Override
				public Session openSession() {
					Session session = Mockito.mock(Session.class);
					Query query = Mockito.mock(Query.class);

					Mockito.when(
						query.list()
					).thenReturn(
						Collections.singletonList(_TEST_MODEL)
					);

					Mockito.when(
						session.createQuery(Mockito.anyString())
					).thenReturn(
						query
					);

					return session;
				}

			},
			_FETCH_PATH, "", "",
			new FinderColumn<>(
				"t.", "col", FinderColumn.Type.LONG, "=", true, true,
				testModel -> 0L));

	private interface TestModel extends BaseModel<TestModel> {
	}

}
