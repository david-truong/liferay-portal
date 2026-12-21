/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.change.tracking.internal.messaging.test;

import com.liferay.arquillian.extension.junit.bridge.junit.Arquillian;
import com.liferay.change.tracking.constants.CTDestinationNames;
import com.liferay.change.tracking.constants.CTPublishEventConstants;
import com.liferay.change.tracking.internal.test.util.CTCollectionTestUtil;
import com.liferay.change.tracking.model.CTCollection;
import com.liferay.change.tracking.service.CTCollectionLocalService;
import com.liferay.change.tracking.service.CTCollectionService;
import com.liferay.journal.test.util.JournalTestUtil;
import com.liferay.petra.lang.SafeCloseable;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.kernel.change.tracking.CTCollectionThreadLocal;
import com.liferay.portal.kernel.messaging.Message;
import com.liferay.portal.kernel.messaging.MessageListener;
import com.liferay.portal.kernel.test.rule.AggregateTestRule;
import com.liferay.portal.kernel.test.rule.Sync;
import com.liferay.portal.kernel.test.util.BundleContextTestUtil;
import com.liferay.portal.kernel.test.util.RandomTestUtil;
import com.liferay.portal.kernel.test.util.TestPropsValues;
import com.liferay.portal.kernel.util.MapUtil;
import com.liferay.portal.kernel.util.Validator;
import com.liferay.portal.test.rule.Inject;
import com.liferay.portal.test.rule.LiferayIntegrationTestRule;
import com.liferay.portal.test.rule.PermissionCheckerMethodTestRule;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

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
@Sync(destinationNames = CTDestinationNames.CT_COLLECTION_PUBLISH_EVENT)
public class CTCollectionPublishEventTest {

	@ClassRule
	@Rule
	public static final AggregateTestRule aggregateTestRule =
		new AggregateTestRule(
			new LiferayIntegrationTestRule(),
			PermissionCheckerMethodTestRule.INSTANCE);

	@Before
	public void setUp() {
		BundleContext bundleContext = BundleContextTestUtil.getBundleContext(
			CTCollectionPublishEventTest.class);

		_serviceRegistration = bundleContext.registerService(
			MessageListener.class, _messages::add,
			MapUtil.singletonDictionary(
				"destination.name",
				CTDestinationNames.CT_COLLECTION_PUBLISH_EVENT));
	}

	@After
	public void tearDown() {
		_serviceRegistration.unregister();
	}

	@Test
	public void testPublishFailureEvent() throws Exception {
		CTCollection ctCollection =
			CTCollectionTestUtil.createCTCollectionWithConflict(
				TestPropsValues.getUser());

		CTCollectionTestUtil.publishCTCollectionWithError(
			ctCollection.getCtCollectionId());

		Message message = _getMessage(ctCollection.getCtCollectionId());

		Assert.assertNotNull(message);

		_assertMessage(ctCollection, message);

		Assert.assertTrue(
			message.getBoolean(CTPublishEventConstants.KEY_CONFLICTS));
		Assert.assertTrue(
			Validator.isNotNull(
				message.getString(CTPublishEventConstants.KEY_ERROR_MESSAGE)));
		Assert.assertEquals(
			CTPublishEventConstants.STATUS_FAILURE,
			message.getString(CTPublishEventConstants.KEY_STATUS));
	}

	@Test
	public void testPublishSuccessEvent() throws Exception {
		CTCollection ctCollection = _ctCollectionLocalService.addCTCollection(
			null, TestPropsValues.getCompanyId(), TestPropsValues.getUserId(),
			0, RandomTestUtil.randomString(), null);

		try (SafeCloseable safeCloseable =
				CTCollectionThreadLocal.setCTCollectionIdWithSafeCloseable(
					ctCollection.getCtCollectionId())) {

			JournalTestUtil.addArticle(
				TestPropsValues.getGroupId(), RandomTestUtil.randomString(),
				StringPool.BLANK);
		}

		_ctCollectionService.publishCTCollection(
			TestPropsValues.getUserId(), ctCollection.getCtCollectionId());

		Message message = _getMessage(ctCollection.getCtCollectionId());

		Assert.assertNotNull(message);

		_assertMessage(ctCollection, message);

		Assert.assertFalse(
			message.getBoolean(CTPublishEventConstants.KEY_CONFLICTS));
		Assert.assertNull(
			message.get(CTPublishEventConstants.KEY_ERROR_MESSAGE));
		Assert.assertEquals(
			CTPublishEventConstants.STATUS_SUCCESS,
			message.getString(CTPublishEventConstants.KEY_STATUS));
	}

	private void _assertMessage(CTCollection ctCollection, Message message)
		throws Exception {

		Assert.assertTrue(
			message.getLong(CTPublishEventConstants.KEY_BACKGROUND_TASK_ID) >
				0);
		Assert.assertEquals(
			ctCollection.getCompanyId(),
			message.getLong(CTPublishEventConstants.KEY_COMPANY_ID));
		Assert.assertEquals(
			ctCollection.getName(),
			message.getString(CTPublishEventConstants.KEY_CT_COLLECTION_NAME));
		Assert.assertTrue(
			message.getLong(CTPublishEventConstants.KEY_EVENT_DATE) > 0);
		Assert.assertEquals(
			TestPropsValues.getUserId(),
			message.getLong(CTPublishEventConstants.KEY_USER_ID));
	}

	private Message _getMessage(long ctCollectionId) {
		for (Message message : _messages) {
			if (message.getLong(CTPublishEventConstants.KEY_CT_COLLECTION_ID) ==
					ctCollectionId) {

				return message;
			}
		}

		return null;
	}

	@Inject
	private CTCollectionLocalService _ctCollectionLocalService;

	@Inject
	private CTCollectionService _ctCollectionService;

	private final List<Message> _messages = new CopyOnWriteArrayList<>();
	private ServiceRegistration<MessageListener> _serviceRegistration;

}
