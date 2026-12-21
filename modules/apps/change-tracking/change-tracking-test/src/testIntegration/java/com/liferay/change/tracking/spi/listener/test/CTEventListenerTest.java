/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.change.tracking.spi.listener.test;

import com.liferay.arquillian.extension.junit.bridge.junit.Arquillian;
import com.liferay.change.tracking.model.CTCollection;
import com.liferay.change.tracking.model.CTProcess;
import com.liferay.change.tracking.service.CTCollectionLocalService;
import com.liferay.change.tracking.service.CTProcessLocalService;
import com.liferay.change.tracking.spi.exception.CTEventException;
import com.liferay.change.tracking.spi.listener.CTEventListener;
import com.liferay.journal.model.JournalFolder;
import com.liferay.journal.service.JournalFolderLocalService;
import com.liferay.journal.test.util.JournalFolderFixture;
import com.liferay.petra.lang.SafeCloseable;
import com.liferay.petra.string.StringBundler;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.background.task.model.BackgroundTask;
import com.liferay.portal.background.task.service.BackgroundTaskLocalService;
import com.liferay.portal.kernel.backgroundtask.constants.BackgroundTaskConstants;
import com.liferay.portal.kernel.change.tracking.CTCollectionThreadLocal;
import com.liferay.portal.kernel.model.Group;
import com.liferay.portal.kernel.test.rule.AggregateTestRule;
import com.liferay.portal.kernel.test.rule.DeleteAfterTestRun;
import com.liferay.portal.kernel.test.util.BundleContextTestUtil;
import com.liferay.portal.kernel.test.util.GroupTestUtil;
import com.liferay.portal.kernel.test.util.RandomTestUtil;
import com.liferay.portal.kernel.test.util.TestPropsValues;
import com.liferay.portal.kernel.util.HashMapDictionaryBuilder;
import com.liferay.portal.kernel.workflow.WorkflowConstants;
import com.liferay.portal.test.log.LogCapture;
import com.liferay.portal.test.log.LogEntry;
import com.liferay.portal.test.log.LoggerTestUtil;
import com.liferay.portal.test.rule.Inject;
import com.liferay.portal.test.rule.LiferayIntegrationTestRule;
import com.liferay.portal.test.rule.PermissionCheckerMethodTestRule;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.ClassRule;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import org.osgi.framework.BundleContext;
import org.osgi.framework.ServiceRegistration;

/**
 * @author David Truong
 */
@RunWith(Arquillian.class)
public class CTEventListenerTest {

	@ClassRule
	@Rule
	public static final AggregateTestRule aggregateTestRule =
		new AggregateTestRule(
			new LiferayIntegrationTestRule(),
			PermissionCheckerMethodTestRule.INSTANCE);

	@Before
	public void setUp() throws Exception {
		_group = GroupTestUtil.addGroup();

		_ctCollection = _ctCollectionLocalService.addCTCollection(
			null, TestPropsValues.getCompanyId(), TestPropsValues.getUserId(),
			0, CTEventListenerTest.class.getSimpleName(), null);

		try (SafeCloseable safeCloseable =
				CTCollectionThreadLocal.setCTCollectionIdWithSafeCloseable(
					_ctCollection.getCtCollectionId())) {

			_journalFolder = _journalFolderFixture.addFolder(
				_group.getGroupId(), RandomTestUtil.randomString());
		}
	}

	@After
	public void tearDown() {
		for (ServiceRegistration<CTEventListener> serviceRegistration :
				_serviceRegistrations) {

			serviceRegistration.unregister();
		}
	}

	@Test
	public void testOnAfterPublish() throws Exception {
		_registerTestCTEventListener(null, null, 1);
		_registerTestCTEventListener(null, null, 2);

		Assert.assertEquals(
			BackgroundTaskConstants.STATUS_SUCCESSFUL, _publish());

		long ctCollectionId = _ctCollection.getCtCollectionId();

		Assert.assertEquals(
			Arrays.asList(
				_getEvent(2, "onBeforePublish", ctCollectionId),
				_getEvent(1, "onBeforePublish", ctCollectionId),
				_getEvent(
					2, "onAfterPublish",
					CTCollectionThreadLocal.CT_COLLECTION_ID_PRODUCTION),
				_getEvent(
					1, "onAfterPublish",
					CTCollectionThreadLocal.CT_COLLECTION_ID_PRODUCTION),
				_getEvent(
					2, "onAfterPublishCommit",
					CTCollectionThreadLocal.CT_COLLECTION_ID_PRODUCTION),
				_getEvent(
					1, "onAfterPublishCommit",
					CTCollectionThreadLocal.CT_COLLECTION_ID_PRODUCTION)),
			_events);

		_assertPublished(true);
		Assert.assertEquals(Collections.emptyList(), _throwables);
	}

	@Test
	public void testOnAfterPublishWithCTEventException() throws Exception {
		CTEventException ctEventException = new CTEventException(
			RandomTestUtil.randomString());

		TestCTEventListener testCTEventListener = _registerTestCTEventListener(
			ctEventException, "onAfterPublish", 1);

		try (LogCapture logCapture = LoggerTestUtil.configureLog4JLogger(
				"com.liferay.change.tracking.internal.CTServiceRegistry",
				LoggerTestUtil.ERROR)) {

			Assert.assertEquals(
				BackgroundTaskConstants.STATUS_SUCCESSFUL, _publish());

			List<LogEntry> logEntries = logCapture.getLogEntries();

			Assert.assertEquals(logEntries.toString(), 1, logEntries.size());

			LogEntry logEntry = logEntries.get(0);

			Assert.assertEquals(
				StringBundler.concat(
					"On after publish callback failure for change tracking ",
					"collection ", _ctCollection.getCtCollectionId(), " by ",
					testCTEventListener),
				logEntry.getMessage());
			Assert.assertSame(ctEventException, logEntry.getThrowable());
		}

		Assert.assertEquals(
			Arrays.asList(
				_getEvent(
					1, "onBeforePublish", _ctCollection.getCtCollectionId()),
				_getEvent(
					1, "onAfterPublish",
					CTCollectionThreadLocal.CT_COLLECTION_ID_PRODUCTION),
				_getEvent(
					1, "onAfterPublishCommit",
					CTCollectionThreadLocal.CT_COLLECTION_ID_PRODUCTION)),
			_events);

		_assertPublished(true);
	}

	@Test
	public void testOnAfterPublishWithRuntimeException() throws Exception {
		RuntimeException runtimeException = new RuntimeException(
			RandomTestUtil.randomString());

		_registerTestCTEventListener(runtimeException, "onAfterPublish", 1);

		_assertFailedPublish(runtimeException);

		Assert.assertEquals(
			Arrays.asList(
				_getEvent(
					1, "onBeforePublish", _ctCollection.getCtCollectionId()),
				_getEvent(
					1, "onAfterPublish",
					CTCollectionThreadLocal.CT_COLLECTION_ID_PRODUCTION),
				_getEvent(
					1, "onPublishFailure",
					CTCollectionThreadLocal.CT_COLLECTION_ID_PRODUCTION)),
			_events);
	}

	@Test
	public void testOnBeforePublishWithRuntimeException() throws Exception {
		RuntimeException runtimeException = new RuntimeException(
			RandomTestUtil.randomString());

		_registerTestCTEventListener(runtimeException, "onBeforePublish", 1);

		_assertFailedPublish(runtimeException);

		Assert.assertEquals(
			Arrays.asList(
				_getEvent(
					1, "onBeforePublish", _ctCollection.getCtCollectionId()),
				_getEvent(
					1, "onPublishFailure",
					CTCollectionThreadLocal.CT_COLLECTION_ID_PRODUCTION)),
			_events);
	}

	private void _assertFailedPublish(RuntimeException runtimeException)
		throws Exception {

		try (LogCapture logCapture = LoggerTestUtil.configureLog4JLogger(
				"com.liferay.portal.background.task.internal.messaging." +
					"BackgroundTaskMessageListener",
				LoggerTestUtil.ERROR)) {

			Assert.assertEquals(
				BackgroundTaskConstants.STATUS_FAILED, _publish());

			List<LogEntry> logEntries = logCapture.getLogEntries();

			Assert.assertEquals(logEntries.toString(), 1, logEntries.size());

			LogEntry logEntry = logEntries.get(0);

			Assert.assertEquals(
				"Unable to execute background task", logEntry.getMessage());
			Assert.assertSame(runtimeException, logEntry.getThrowable());
		}

		_assertPublished(false);
		Assert.assertEquals(
			Collections.singletonList(runtimeException), _throwables);
	}

	private void _assertPublished(boolean published) throws Exception {
		CTCollection ctCollection = _ctCollectionLocalService.getCTCollection(
			_ctCollection.getCtCollectionId());

		JournalFolder journalFolder = _journalFolderLocalService.fetchFolder(
			_journalFolder.getFolderId());

		if (published) {
			Assert.assertEquals(
				WorkflowConstants.STATUS_APPROVED, ctCollection.getStatus());
			Assert.assertNotNull(journalFolder);
		}
		else {
			Assert.assertEquals(
				WorkflowConstants.STATUS_DRAFT, ctCollection.getStatus());
			Assert.assertNull(journalFolder);
		}
	}

	private String _getEvent(
		int serviceRanking, String methodName, long ctCollectionId) {

		return StringBundler.concat(
			serviceRanking, StringPool.POUND, methodName, StringPool.POUND,
			ctCollectionId);
	}

	private int _publish() throws Exception {
		CTProcess ctProcess = _ctProcessLocalService.addCTProcess(
			_ctCollection.getUserId(), _ctCollection.getCtCollectionId());

		BackgroundTask backgroundTask =
			_backgroundTaskLocalService.getBackgroundTask(
				ctProcess.getBackgroundTaskId());

		return backgroundTask.getStatus();
	}

	private TestCTEventListener _registerTestCTEventListener(
		Exception exception, String failingMethodName, int serviceRanking) {

		BundleContext bundleContext = BundleContextTestUtil.getBundleContext(
			CTEventListenerTest.class);

		TestCTEventListener testCTEventListener = new TestCTEventListener(
			exception, failingMethodName, serviceRanking);

		_serviceRegistrations.add(
			bundleContext.registerService(
				CTEventListener.class, testCTEventListener,
				HashMapDictionaryBuilder.<String, Object>put(
					"service.ranking", serviceRanking
				).build()));

		return testCTEventListener;
	}

	@Inject
	private static JournalFolderLocalService _journalFolderLocalService;

	@Inject
	private BackgroundTaskLocalService _backgroundTaskLocalService;

	@DeleteAfterTestRun
	private CTCollection _ctCollection;

	@Inject
	private CTCollectionLocalService _ctCollectionLocalService;

	@Inject
	private CTProcessLocalService _ctProcessLocalService;

	private final List<String> _events = new ArrayList<>();

	@DeleteAfterTestRun
	private Group _group;

	private JournalFolder _journalFolder;
	private final JournalFolderFixture _journalFolderFixture =
		new JournalFolderFixture(_journalFolderLocalService);
	private final List<ServiceRegistration<CTEventListener>>
		_serviceRegistrations = new ArrayList<>();
	private final List<Throwable> _throwables = new ArrayList<>();

	private class TestCTEventListener implements CTEventListener {

		@Override
		public void onAfterPublish(long ctCollectionId)
			throws CTEventException {

			_record("onAfterPublish", ctCollectionId);
		}

		@Override
		public void onAfterPublishCommit(long ctCollectionId)
			throws CTEventException {

			_record("onAfterPublishCommit", ctCollectionId);
		}

		@Override
		public void onBeforePublish(long ctCollectionId)
			throws CTEventException {

			_record("onBeforePublish", ctCollectionId);
		}

		@Override
		public void onPublishFailure(long ctCollectionId, Throwable throwable)
			throws CTEventException {

			if (ctCollectionId == _ctCollection.getCtCollectionId()) {
				_throwables.add(throwable);
			}

			_record("onPublishFailure", ctCollectionId);
		}

		private TestCTEventListener(
			Exception exception, String failingMethodName,
			int serviceRanking) {

			_exception = exception;
			_failingMethodName = failingMethodName;
			_serviceRanking = serviceRanking;
		}

		private void _record(String methodName, long ctCollectionId)
			throws CTEventException {

			if (ctCollectionId != _ctCollection.getCtCollectionId()) {
				return;
			}

			_events.add(
				_getEvent(
					_serviceRanking, methodName,
					CTCollectionThreadLocal.getCTCollectionId()));

			if (!methodName.equals(_failingMethodName)) {
				return;
			}

			if (_exception instanceof CTEventException ctEventException) {
				throw ctEventException;
			}

			throw (RuntimeException)_exception;
		}

		private final Exception _exception;
		private final String _failingMethodName;
		private final int _serviceRanking;

	}

}
