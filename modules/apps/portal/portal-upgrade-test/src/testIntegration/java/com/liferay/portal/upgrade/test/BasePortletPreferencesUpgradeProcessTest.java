/**
 * SPDX-FileCopyrightText: (c) 2024 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.portal.upgrade.test;

import com.liferay.arquillian.extension.junit.bridge.junit.Arquillian;
import com.liferay.change.tracking.model.CTCollection;
import com.liferay.change.tracking.service.CTCollectionLocalService;
import com.liferay.layout.test.util.LayoutTestUtil;
import com.liferay.petra.lang.SafeCloseable;
import com.liferay.petra.string.StringBundler;
import com.liferay.portal.kernel.cache.CacheRegistryUtil;
import com.liferay.portal.kernel.change.tracking.CTCollectionThreadLocal;
import com.liferay.portal.kernel.dao.orm.DynamicQuery;
import com.liferay.portal.kernel.dao.orm.RestrictionsFactoryUtil;
import com.liferay.portal.kernel.model.CompanyConstants;
import com.liferay.portal.kernel.model.Group;
import com.liferay.portal.kernel.model.Layout;
import com.liferay.portal.kernel.model.PortletPreferenceValue;
import com.liferay.portal.kernel.model.PortletPreferences;
import com.liferay.portal.kernel.portlet.PortletPreferencesFactoryUtil;
import com.liferay.portal.kernel.security.auth.CompanyThreadLocal;
import com.liferay.portal.kernel.service.PortletPreferenceValueLocalService;
import com.liferay.portal.kernel.service.PortletPreferencesLocalService;
import com.liferay.portal.kernel.test.rule.AggregateTestRule;
import com.liferay.portal.kernel.test.rule.CompanyProviderClassTestRule;
import com.liferay.portal.kernel.test.rule.DeleteAfterTestRun;
import com.liferay.portal.kernel.test.util.GroupTestUtil;
import com.liferay.portal.kernel.test.util.RandomTestUtil;
import com.liferay.portal.kernel.test.util.TestPropsValues;
import com.liferay.portal.kernel.upgrade.BasePortletPreferencesUpgradeProcess;
import com.liferay.portal.kernel.util.PortalUtil;
import com.liferay.portal.kernel.util.PortletKeys;
import com.liferay.portal.test.rule.Inject;
import com.liferay.portal.test.rule.LiferayIntegrationTestRule;

import java.util.List;

import org.junit.Assert;
import org.junit.Before;
import org.junit.ClassRule;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * @author István András Dézsi
 */
@RunWith(Arquillian.class)
public class BasePortletPreferencesUpgradeProcessTest
	extends BasePortletPreferencesUpgradeProcess {

	@ClassRule
	@Rule
	public static final AggregateTestRule aggregateTestRule =
		new LiferayIntegrationTestRule() {
			{
				skipTestRule(CompanyProviderClassTestRule.INSTANCE);
			}
		};

	@Before
	public void setUp() throws Exception {
		try (SafeCloseable safeCloseable =
				CompanyThreadLocal.setCompanyIdWithSafeCloseable(
					PortalUtil.getDefaultCompanyId())) {

			_testGroup = GroupTestUtil.addGroupToCompany(
				PortalUtil.getDefaultCompanyId());

			_testLayout = LayoutTestUtil.addTypePortletLayout(_testGroup);
		}
	}

	@Test
	public void testUpgradeGroupPortletPreferences() throws Exception {
		PortletPreferences portletPreferences =
			_portletPreferencesLocalService.addPortletPreferences(
				CompanyConstants.SYSTEM, _testGroup.getGroupId(),
				PortletKeys.PREFS_OWNER_TYPE_GROUP, -1, "test", null,
				"<portlet-preferences><preference><name>testName</name>" +
					"<value>testValue1</value><value>testValue2</value>" +
						"</preference></portlet-preferences>");

		Assert.assertEquals(
			CompanyConstants.SYSTEM, portletPreferences.getCompanyId());

		List<PortletPreferenceValue> portletPreferenceValues =
			_getPortletPreferenceValues(
				portletPreferences.getPortletPreferencesId());

		_assertCompanyIds(CompanyConstants.SYSTEM, portletPreferenceValues);

		upgrade();

		CacheRegistryUtil.clear();

		portletPreferences =
			_portletPreferencesLocalService.getPortletPreferences(
				portletPreferences.getPortletPreferencesId());

		Assert.assertEquals(
			PortalUtil.getDefaultCompanyId(),
			portletPreferences.getCompanyId());

		portletPreferenceValues = _getPortletPreferenceValues(
			portletPreferences.getPortletPreferencesId());

		_assertCompanyIds(
			PortalUtil.getDefaultCompanyId(), portletPreferenceValues);
	}

	@Test
	public void testUpgradeLayoutPortletPreferences() throws Exception {
		PortletPreferences portletPreferences =
			_portletPreferencesLocalService.addPortletPreferences(
				CompanyConstants.SYSTEM, PortletKeys.PREFS_OWNER_ID_DEFAULT,
				PortletKeys.PREFS_OWNER_TYPE_LAYOUT, _testLayout.getPlid(),
				"test", null,
				"<portlet-preferences><preference><name>testName</name>" +
					"<value>testValue1</value><value>testValue2</value>" +
						"</preference></portlet-preferences>");

		Assert.assertEquals(
			CompanyConstants.SYSTEM, portletPreferences.getCompanyId());

		List<PortletPreferenceValue> portletPreferenceValues =
			_getPortletPreferenceValues(
				portletPreferences.getPortletPreferencesId());

		_assertCompanyIds(CompanyConstants.SYSTEM, portletPreferenceValues);

		upgrade();

		CacheRegistryUtil.clear();

		portletPreferences =
			_portletPreferencesLocalService.getPortletPreferences(
				portletPreferences.getPortletPreferencesId());

		Assert.assertEquals(
			PortalUtil.getDefaultCompanyId(),
			portletPreferences.getCompanyId());

		portletPreferenceValues = _getPortletPreferenceValues(
			portletPreferences.getPortletPreferencesId());

		_assertCompanyIds(
			PortalUtil.getDefaultCompanyId(), portletPreferenceValues);
	}

	@Test
	public void testUpgradePublicationPortletPreferences() throws Exception {
		_ctCollection = _ctCollectionLocalService.addCTCollection(
			null, TestPropsValues.getCompanyId(), TestPropsValues.getUserId(),
			0, RandomTestUtil.randomString(), RandomTestUtil.randomString());

		PortletPreferences portletPreferences =
			_portletPreferencesLocalService.addPortletPreferences(
				_testLayout.getCompanyId(), PortletKeys.PREFS_OWNER_ID_DEFAULT,
				PortletKeys.PREFS_OWNER_TYPE_LAYOUT, _testLayout.getPlid(),
				"test", null, _getPreferencesXML("production"));

		try (SafeCloseable safeCloseable =
				CTCollectionThreadLocal.setCTCollectionIdWithSafeCloseable(
					_ctCollection.getCtCollectionId())) {

			_portletPreferencesLocalService.updatePreferences(
				PortletKeys.PREFS_OWNER_ID_DEFAULT,
				PortletKeys.PREFS_OWNER_TYPE_LAYOUT, _testLayout.getPlid(),
				"test", _getPreferencesXML("publication"));
		}

		upgrade();

		CacheRegistryUtil.clear();

		_assertPreferences(
			"production", portletPreferences.getPortletPreferencesId());

		try (SafeCloseable safeCloseable =
				CTCollectionThreadLocal.setCTCollectionIdWithSafeCloseable(
					_ctCollection.getCtCollectionId())) {

			_assertPreferences(
				"publication", portletPreferences.getPortletPreferencesId());
		}
	}

	@Override
	protected String[] getPortletIds() {
		return new String[] {"test"};
	}

	@Override
	protected String upgradePreferences(
			long companyId, long ownerId, int ownerType, long plid,
			String portletId, String xml)
		throws Exception {

		jakarta.portlet.PortletPreferences jxPortletPreferences =
			PortletPreferencesFactoryUtil.fromXML(
				companyId, ownerId, ownerType, plid, portletId, xml);

		String changedValue = jxPortletPreferences.getValue(
			"changedName", null);

		if (changedValue != null) {
			jxPortletPreferences.setValue(
				"changedName", changedValue + "Upgraded");
		}

		String oldValue = jxPortletPreferences.getValue("oldName", null);

		if (oldValue != null) {
			jxPortletPreferences.setValue("newName", oldValue);

			jxPortletPreferences.reset("oldName");
		}

		return PortletPreferencesFactoryUtil.toXML(jxPortletPreferences);
	}

	private void _assertCompanyIds(
		long companyId, List<PortletPreferenceValue> portletPreferenceValues) {

		Assert.assertNotEquals(0, portletPreferenceValues.size());

		for (PortletPreferenceValue portletPreferenceValue :
				portletPreferenceValues) {

			Assert.assertEquals(
				companyId, portletPreferenceValue.getCompanyId());
		}
	}

	private void _assertPreferences(
			String expectedValue, long portletPreferencesId)
		throws Exception {

		jakarta.portlet.PortletPreferences jxPortletPreferences =
			_portletPreferenceValueLocalService.getPreferences(
				_portletPreferencesLocalService.getPortletPreferences(
					portletPreferencesId));

		Assert.assertArrayEquals(
			new String[] {expectedValue + "Upgraded"},
			jxPortletPreferences.getValues("changedName", null));
		Assert.assertArrayEquals(
			new String[] {expectedValue},
			jxPortletPreferences.getValues("newName", null));
		Assert.assertNull(jxPortletPreferences.getValues("oldName", null));
	}

	private List<PortletPreferenceValue> _getPortletPreferenceValues(
		long portletPreferencesId) {

		DynamicQuery dynamicQuery =
			_portletPreferenceValueLocalService.dynamicQuery();

		dynamicQuery.add(
			RestrictionsFactoryUtil.eq(
				"portletPreferencesId", portletPreferencesId));

		return _portletPreferenceValueLocalService.dynamicQuery(dynamicQuery);
	}

	private String _getPreferencesXML(String value) {
		return StringBundler.concat(
			"<portlet-preferences><preference><name>changedName</name><value>",
			value, "</value></preference><preference><name>oldName</name>",
			"<value>", value, "</value></preference></portlet-preferences>");
	}

	@DeleteAfterTestRun
	private CTCollection _ctCollection;

	@Inject
	private CTCollectionLocalService _ctCollectionLocalService;

	@Inject
	private PortletPreferenceValueLocalService
		_portletPreferenceValueLocalService;

	@Inject
	private PortletPreferencesLocalService _portletPreferencesLocalService;

	@DeleteAfterTestRun
	private Group _testGroup;

	@DeleteAfterTestRun
	private Layout _testLayout;

}