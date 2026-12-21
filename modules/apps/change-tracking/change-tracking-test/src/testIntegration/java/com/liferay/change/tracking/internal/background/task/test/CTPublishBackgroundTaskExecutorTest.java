/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.change.tracking.internal.background.task.test;

import com.liferay.arquillian.extension.junit.bridge.junit.Arquillian;
import com.liferay.change.tracking.constants.CTConstants;
import com.liferay.change.tracking.model.CTCollection;
import com.liferay.change.tracking.model.CTEntry;
import com.liferay.change.tracking.service.CTCollectionLocalService;
import com.liferay.change.tracking.service.CTCollectionService;
import com.liferay.change.tracking.service.CTEntryLocalService;
import com.liferay.change.tracking.service.CTProcessLocalService;
import com.liferay.document.library.kernel.model.DLFolder;
import com.liferay.document.library.test.util.DLTestUtil;
import com.liferay.petra.lang.SafeCloseable;
import com.liferay.petra.string.StringBundler;
import com.liferay.portal.configuration.test.util.ConfigurationTestUtil;
import com.liferay.portal.kernel.backgroundtask.BackgroundTaskExecutor;
import com.liferay.portal.kernel.backgroundtask.BackgroundTaskStatus;
import com.liferay.portal.kernel.backgroundtask.BackgroundTaskStatusRegistry;
import com.liferay.portal.kernel.change.tracking.CTCollectionThreadLocal;
import com.liferay.portal.kernel.cluster.ClusterExecutorUtil;
import com.liferay.portal.kernel.model.Group;
import com.liferay.portal.kernel.test.rule.AggregateTestRule;
import com.liferay.portal.kernel.test.ReflectionTestUtil;
import com.liferay.portal.kernel.test.rule.DeleteAfterTestRun;
import com.liferay.portal.kernel.test.util.GroupTestUtil;
import com.liferay.portal.kernel.test.util.RandomTestUtil;
import com.liferay.portal.kernel.test.util.TestPropsValues;
import com.liferay.portal.kernel.util.HashMapDictionaryBuilder;
import com.liferay.portal.kernel.util.ProxyUtil;
import com.liferay.portal.test.log.LogCapture;
import com.liferay.portal.test.log.LogEntry;
import com.liferay.portal.test.log.LoggerTestUtil;
import com.liferay.portal.test.rule.Inject;
import com.liferay.portal.test.rule.LiferayIntegrationTestRule;
import com.liferay.portal.test.rule.PermissionCheckerMethodTestRule;

import java.io.Serializable;

import java.util.ArrayList;
import java.util.List;

import org.junit.After;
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
public class CTPublishBackgroundTaskExecutorTest {

	@ClassRule
	@Rule
	public static final AggregateTestRule aggregateTestRule =
		new AggregateTestRule(
			new LiferayIntegrationTestRule(),
			PermissionCheckerMethodTestRule.INSTANCE);

	@Before
	public void setUp() throws Exception {
		_ctCollection = _ctCollectionLocalService.addCTCollection(
			null, TestPropsValues.getCompanyId(), TestPropsValues.getUserId(),
			0, CTPublishBackgroundTaskExecutorTest.class.getSimpleName(), null);

		_group = GroupTestUtil.addGroup();
	}

	@After
	public void tearDown() throws Exception {
		ConfigurationTestUtil.deleteConfiguration(_CONFIGURATION_PID);

		GroupTestUtil.deleteGroup(_group);
	}

	@Test
	public void testExecute() throws Exception {
		Assert.assertFalse(ClusterExecutorUtil.isEnabled());

		_addDLFileEntries(5);

		ConfigurationTestUtil.saveConfiguration(
			_CONFIGURATION_PID,
			HashMapDictionaryBuilder.<String, Object>put(
				"entityCacheThreshold", 2
			).build());

		List<Serializable> percentages = new ArrayList<>();

		BackgroundTaskStatus backgroundTaskStatus = new BackgroundTaskStatus() {

			@Override
			public void setAttribute(String key, Serializable value) {
				if (key.equals("percentage")) {
					percentages.add(value);
				}

				super.setAttribute(key, value);
			}

		};

		BackgroundTaskStatusRegistry backgroundTaskStatusRegistry =
			ReflectionTestUtil.getAndSetFieldValue(
				_backgroundTaskExecutor, "_backgroundTaskStatusRegistry",
				ProxyUtil.newProxyInstance(
					BackgroundTaskStatusRegistry.class.getClassLoader(),
					new Class<?>[] {BackgroundTaskStatusRegistry.class},
					(proxy, method, arguments) -> backgroundTaskStatus));

		try (LogCapture logCapture = LoggerTestUtil.configureLog4JLogger(
				"com.liferay.change.tracking.internal.background.task." +
					"CTPublishBackgroundTaskExecutor",
				LoggerTestUtil.DEBUG)) {

			_ctCollectionService.publishCTCollection(
				TestPropsValues.getUserId(), _ctCollection.getCtCollectionId());

			List<LogEntry> logEntries = logCapture.getLogEntries();

			Assert.assertFalse(
				logEntries.toString(),
				_hasClearEntityCacheLogEntry(logEntries));
		}
		finally {
			ReflectionTestUtil.setFieldValue(
				_backgroundTaskExecutor, "_backgroundTaskStatusRegistry",
				backgroundTaskStatusRegistry);
		}

		Assert.assertTrue(percentages.toString(), percentages.size() > 1);

		List<Double> expectedPercentages = new ArrayList<>();

		for (int i = 1; i <= percentages.size(); i++) {
			expectedPercentages.add((double)i / percentages.size());
		}

		Assert.assertEquals(expectedPercentages, percentages);
	}

	@Test
	public void testExecuteWithPublishBlockers() throws Exception {
		CTEntry ctEntry = _ctEntryLocalService.createCTEntry(
			RandomTestUtil.nextLong());

		ctEntry.setCompanyId(_ctCollection.getCompanyId());
		ctEntry.setUserId(_ctCollection.getUserId());
		ctEntry.setCtCollectionId(_ctCollection.getCtCollectionId());
		ctEntry.setModelClassNameId(RandomTestUtil.nextLong());
		ctEntry.setModelClassPK(RandomTestUtil.nextLong());
		ctEntry.setChangeType(CTConstants.CT_CHANGE_TYPE_ADDITION);

		ctEntry = _ctEntryLocalService.addCTEntry(ctEntry);

		try (LogCapture logCapture = LoggerTestUtil.configureLog4JLogger(
				"com.liferay.portal.background.task.internal.messaging." +
					"BackgroundTaskMessageListener",
				LoggerTestUtil.ERROR)) {

			_ctProcessLocalService.addCTProcess(
				TestPropsValues.getUserId(), _ctCollection.getCtCollectionId());

			List<LogEntry> logEntries = logCapture.getLogEntries();

			Assert.assertEquals(logEntries.toString(), 1, logEntries.size());

			LogEntry logEntry = logEntries.get(0);

			Throwable throwable = logEntry.getThrowable();

			Assert.assertEquals(
				StringBundler.concat(
					"Unable to publish ", _ctCollection.getName(),
					" because service for ", ctEntry.getModelClassNameId(),
					" is missing"),
				throwable.getMessage());
		}
	}

	private void _addDLFileEntries(int count) throws Exception {
		try (SafeCloseable safeCloseable =
				CTCollectionThreadLocal.setCTCollectionIdWithSafeCloseable(
					_ctCollection.getCtCollectionId())) {

			DLFolder dlFolder = DLTestUtil.addDLFolder(_group.getGroupId());

			for (int i = 0; i < count; i++) {
				DLTestUtil.addDLFileEntry(dlFolder.getFolderId());
			}
		}
	}

	private boolean _hasClearEntityCacheLogEntry(List<LogEntry> logEntries) {
		for (LogEntry logEntry : logEntries) {
			String message = logEntry.getMessage();

			if (message.startsWith("Clearing the entity cache")) {
				return true;
			}
		}

		return false;
	}

	private static final String _CONFIGURATION_PID =
		"com.liferay.change.tracking.internal.configuration." +
			"CTEntityCacheConfiguration";

	@Inject(
		filter = "background.task.executor.class.name=com.liferay.change.tracking.internal.background.task.CTPublishBackgroundTaskExecutor"
	)
	private BackgroundTaskExecutor _backgroundTaskExecutor;

	@DeleteAfterTestRun
	private CTCollection _ctCollection;

	@Inject
	private CTCollectionLocalService _ctCollectionLocalService;

	@Inject
	private CTCollectionService _ctCollectionService;

	@Inject
	private CTEntryLocalService _ctEntryLocalService;

	@Inject
	private CTProcessLocalService _ctProcessLocalService;

	private Group _group;

}