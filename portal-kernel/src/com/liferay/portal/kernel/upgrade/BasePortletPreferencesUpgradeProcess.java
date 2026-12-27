/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.portal.kernel.upgrade;

import com.liferay.petra.function.UnsafeConsumer;
import com.liferay.petra.function.UnsafeFunction;
import com.liferay.petra.string.StringBundler;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.kernel.dao.db.DBManagerUtil;
import com.liferay.portal.kernel.dao.db.DBType;
import com.liferay.portal.kernel.dao.jdbc.AutoBatchPreparedStatementUtil;
import com.liferay.portal.kernel.instance.PortalInstancePool;
import com.liferay.portal.kernel.model.ModelHintsUtil;
import com.liferay.portal.kernel.model.PortletConstants;
import com.liferay.portal.kernel.model.PortletPreferenceValue;
import com.liferay.portal.kernel.portlet.PortletPreferencesFactoryUtil;
import com.liferay.portal.kernel.util.LoggingTimer;
import com.liferay.portal.kernel.util.PortletKeys;
import com.liferay.portal.kernel.util.StringUtil;
import com.liferay.portal.kernel.util.Validator;
import com.liferay.portal.kernel.xml.simple.Element;

import jakarta.portlet.PortletPreferences;
import jakarta.portlet.ReadOnlyException;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;

/**
 * @author Jorge Ferrer
 * @author Brian Wing Shun Chan
 */
public abstract class BasePortletPreferencesUpgradeProcess
	extends UpgradeProcess {

	@Override
	protected void doUpgrade() throws Exception {
		updatePortletPreferences();
	}

	protected long getCompanyId(String sql, long primaryKey) throws Exception {
		long companyId = 0;

		try (PreparedStatement preparedStatement = connection.prepareStatement(
				sql)) {

			preparedStatement.setLong(1, primaryKey);

			try (ResultSet resultSet = preparedStatement.executeQuery()) {
				while (resultSet.next()) {
					companyId = resultSet.getLong("companyId");
				}
			}
		}

		return companyId;
	}

	protected Object[] getGroup(long groupId) throws Exception {
		Object[] group = null;

		try (PreparedStatement preparedStatement = connection.prepareStatement(
				"select companyId from Group_ where groupId = ?")) {

			preparedStatement.setLong(1, groupId);

			try (ResultSet resultSet = preparedStatement.executeQuery()) {
				while (resultSet.next()) {
					long companyId = resultSet.getLong("companyId");

					group = new Object[] {groupId, companyId};
				}
			}
		}

		return group;
	}

	protected Object[] getLayout(long plid) throws Exception {
		Object[] layout = null;

		try (PreparedStatement preparedStatement = connection.prepareStatement(
				"select groupId, companyId, privateLayout, layoutId from " +
					"Layout where plid = ?")) {

			preparedStatement.setLong(1, plid);

			try (ResultSet resultSet = preparedStatement.executeQuery()) {
				while (resultSet.next()) {
					long groupId = resultSet.getLong("groupId");
					long companyId = resultSet.getLong("companyId");
					boolean privateLayout = resultSet.getBoolean(
						"privateLayout");
					long layoutId = resultSet.getLong("layoutId");

					layout = new Object[] {
						groupId, companyId, privateLayout, layoutId
					};
				}
			}
		}

		if (layout == null) {
			layout = getLayoutRevision(plid);
		}

		return layout;
	}

	protected Object[] getLayoutRevision(long layoutRevisionId)
		throws Exception {

		Object[] layoutRevision = null;

		try (PreparedStatement preparedStatement = connection.prepareStatement(
				"select groupId, companyId, privateLayout, layoutRevisionId " +
					"from LayoutRevision where layoutRevisionId = ?")) {

			preparedStatement.setLong(1, layoutRevisionId);

			try (ResultSet resultSet = preparedStatement.executeQuery()) {
				while (resultSet.next()) {
					long groupId = resultSet.getLong("groupId");
					long companyId = resultSet.getLong("companyId");
					boolean privateLayout = resultSet.getBoolean(
						"privateLayout");
					long layoutId = resultSet.getLong("layoutRevisionId");

					layoutRevision = new Object[] {
						groupId, companyId, privateLayout, layoutId
					};
				}
			}
		}

		return layoutRevision;
	}

	protected String getLayoutUuid(long plid, long layoutId) throws Exception {
		Object[] layout = getLayout(plid);

		if (layout == null) {
			return null;
		}

		String uuid = null;

		try (PreparedStatement preparedStatement = connection.prepareStatement(
				"select uuid_ from Layout where groupId = ? and " +
					"privateLayout = ? and layoutId = ?")) {

			long groupId = (Long)layout[0];
			boolean privateLayout = (Boolean)layout[2];

			preparedStatement.setLong(1, groupId);
			preparedStatement.setBoolean(2, privateLayout);
			preparedStatement.setLong(3, layoutId);

			try (ResultSet resultSet = preparedStatement.executeQuery()) {
				if (resultSet.next()) {
					uuid = resultSet.getString("uuid_");
				}
			}
		}

		return uuid;
	}

	protected String[] getPortletIds() {
		return new String[0];
	}

	protected String getUpdatePortletPreferencesWhereClause() {
		String[] portletIds = getPortletIds();

		if (portletIds.length == 0) {
			throw new IllegalArgumentException(
				"Subclasses must override getPortletIds or " +
					"getUpdatePortletPreferencesWhereClause");
		}

		StringBundler sb = new StringBundler((portletIds.length * 5) - 1);

		for (int i = 0; i < portletIds.length; i++) {
			String portletId = portletIds[i];

			sb.append("PortletPreferences.portletId ");

			if (portletId.contains(StringPool.PERCENT)) {
				sb.append(" like '");
				sb.append(portletId);
				sb.append("'");
			}
			else {
				sb.append(" = '");
				sb.append(portletId);
				sb.append("'");
			}

			if ((i + 1) >= portletIds.length) {
				continue;
			}

			sb.append(" or ");
		}

		return sb.toString();
	}

	protected void updatePortletPreferences() throws Exception {
		try (LoggingTimer loggingTimer = new LoggingTimer()) {
			if (hasColumn("PortletPreferences", "preferences")) {
				_updatePortletPreferences();
			}
			else {
				_updatePortletPreferenceValues();
			}
		}
	}

	protected void upgradeMultiValuePreference(
			PortletPreferences portletPreferences, String key)
		throws ReadOnlyException {

		String value = portletPreferences.getValue(key, StringPool.BLANK);

		if (Validator.isNotNull(value)) {
			portletPreferences.setValues(key, StringUtil.split(value));
		}
	}

	protected abstract String upgradePreferences(
			long companyId, long ownerId, int ownerType, long plid,
			String portletId, String xml)
		throws Exception;

	private void _addUpdateBatch(
			long ctCollectionId, long portletPreferenceValueId,
			PreferenceValue preferenceValue,
			PreparedStatement preparedStatement)
		throws Exception {

		preparedStatement.setInt(1, preferenceValue._index);
		preparedStatement.setString(2, preferenceValue._getLargeValue());
		preparedStatement.setString(3, preferenceValue._name);
		preparedStatement.setBoolean(4, preferenceValue._readOnly);
		preparedStatement.setString(5, preferenceValue._getSmallValue());
		preparedStatement.setLong(6, ctCollectionId);
		preparedStatement.setLong(7, portletPreferenceValueId);

		preparedStatement.addBatch();
	}

	private void _deleteCTEntry(
			long ctCollectionId, long portletPreferenceValueId)
		throws Exception {

		runSQL(
			StringBundler.concat(
				"delete from CTEntry where ctCollectionId = ", ctCollectionId,
				" and modelClassNameId in (select classNameId from ClassName_ ",
				"where value = '", PortletPreferenceValue.class.getName(),
				"') and modelClassPK = ", portletPreferenceValueId));
	}

	private void _deletePortletPreferences(
			long portletPreferencesId, boolean deletePortletPreferenceValue)
		throws Exception {

		runSQL(
			"delete from PortletPreferences where portletPreferencesId = " +
				portletPreferencesId);

		if (deletePortletPreferenceValue) {
			runSQL(
				"delete from PortletPreferenceValue where " +
					"portletPreferencesId = " + portletPreferencesId);
		}
	}

	private long _getCompanyId(int ownerType, long ownerId, long plid)
		throws Exception {

		long[] companyIds = PortalInstancePool.getCompanyIds();

		if (companyIds.length == 1) {
			return companyIds[0];
		}

		try (PreparedStatement preparedStatement = connection.prepareStatement(
				_getCompanyIdSelectSQL(ownerType, ownerId, plid))) {

			try (ResultSet resultSet = preparedStatement.executeQuery()) {
				if (resultSet.next()) {
					return resultSet.getLong("companyId");
				}
			}
		}

		return 0;
	}

	private String _getCompanyIdSelectSQL(
		int ownerType, long ownerId, long plid) {

		String foreignColumnName = null;
		String foreignTableName = null;

		if (ownerType == PortletKeys.PREFS_OWNER_TYPE_ARCHIVED) {
			foreignColumnName = "portletItemId";
			foreignTableName = "PortletItem";
		}
		else if (ownerType == PortletKeys.PREFS_OWNER_TYPE_COMPANY) {
			foreignColumnName = "companyId";
			foreignTableName = "Company";
		}
		else if (ownerType == PortletKeys.PREFS_OWNER_TYPE_GROUP) {
			foreignColumnName = "groupId";
			foreignTableName = "Group_";
		}
		else if (ownerType == PortletKeys.PREFS_OWNER_TYPE_LAYOUT) {
			foreignColumnName = "plid";
			foreignTableName = "Layout";
		}
		else if (ownerType == PortletKeys.PREFS_OWNER_TYPE_ORGANIZATION) {
			foreignColumnName = "organizationId";
			foreignTableName = "Organization_";
		}
		else if (ownerType == PortletKeys.PREFS_OWNER_TYPE_USER) {
			foreignColumnName = "userId";
			foreignTableName = "User_";
		}
		else {
			throw new IllegalArgumentException(
				"Invalid owner type: " + ownerType);
		}

		StringBundler sb = new StringBundler(8);

		sb.append("select companyId from ");
		sb.append(foreignTableName);
		sb.append(" where ");
		sb.append(foreignTableName);
		sb.append(".");
		sb.append(foreignColumnName);
		sb.append(" = ");

		if (ownerType == PortletKeys.PREFS_OWNER_TYPE_LAYOUT) {
			sb.append(plid);
		}
		else {
			sb.append(ownerId);
		}

		return sb.toString();
	}

	private Map<Long, List<PreferenceValue>> _getPreferenceValuesMap(
			long portletPreferencesId)
		throws Exception {

		Map<Long, List<PreferenceValue>> preferenceValuesMap = new TreeMap<>();

		try (PreparedStatement preparedStatement = connection.prepareStatement(
				StringBundler.concat(
					"select ctCollectionId, portletPreferenceValueId, index_, ",
					"largeValue, name, readOnly, smallValue from ",
					"PortletPreferenceValue where portletPreferencesId = ? ",
					"order by index_ asc"))) {

			preparedStatement.setLong(1, portletPreferencesId);

			try (ResultSet resultSet = preparedStatement.executeQuery()) {
				while (resultSet.next()) {
					String value = resultSet.getString("smallValue");

					if (Validator.isBlank(value)) {
						value = resultSet.getString("largeValue");
					}

					long ctCollectionId = resultSet.getLong("ctCollectionId");

					List<PreferenceValue> preferenceValues =
						preferenceValuesMap.computeIfAbsent(
							ctCollectionId, key -> new ArrayList<>());

					preferenceValues.add(
						new PreferenceValue(
							ctCollectionId, resultSet.getInt("index_"),
							resultSet.getString("name"),
							resultSet.getLong("portletPreferenceValueId"),
							resultSet.getBoolean("readOnly"), value));
				}
			}
		}

		return preferenceValuesMap;
	}

	private Map<String, PreferenceValues> _getPreferenceValuesMap(
		List<PreferenceValue> productionPreferenceValues,
		List<PreferenceValue> publicationPreferenceValues) {

		// A publication only has rows for the values it changed, so show it the
		// production rows for everything else

		Set<Long> publicationPortletPreferenceValueIds = new HashSet<>();

		for (PreferenceValue preferenceValue : publicationPreferenceValues) {
			publicationPortletPreferenceValueIds.add(
				preferenceValue._portletPreferenceValueId);
		}

		Map<String, Map<Integer, PreferenceValue>> preferenceValueMaps =
			new TreeMap<>();

		for (PreferenceValue preferenceValue : productionPreferenceValues) {
			if (publicationPortletPreferenceValueIds.contains(
					preferenceValue._portletPreferenceValueId)) {

				continue;
			}

			Map<Integer, PreferenceValue> preferenceValueMap =
				preferenceValueMaps.computeIfAbsent(
					preferenceValue._name, key -> new TreeMap<>());

			preferenceValueMap.put(preferenceValue._index, preferenceValue);
		}

		for (PreferenceValue preferenceValue : publicationPreferenceValues) {
			Map<Integer, PreferenceValue> preferenceValueMap =
				preferenceValueMaps.computeIfAbsent(
					preferenceValue._name, key -> new TreeMap<>());

			preferenceValueMap.put(preferenceValue._index, preferenceValue);
		}

		Map<String, PreferenceValues> preferenceValuesMap = new TreeMap<>();

		for (Map.Entry<String, Map<Integer, PreferenceValue>> entry :
				preferenceValueMaps.entrySet()) {

			PreferenceValues preferenceValues = new PreferenceValues();

			Map<Integer, PreferenceValue> preferenceValueMap = entry.getValue();

			for (PreferenceValue preferenceValue :
					preferenceValueMap.values()) {

				preferenceValues._preferenceValues.add(preferenceValue);
				preferenceValues._readOnly |= preferenceValue._readOnly;
			}

			preferenceValuesMap.put(entry.getKey(), preferenceValues);
		}

		return preferenceValuesMap;
	}

	private boolean _hasProductionPortletPreferences(long portletPreferencesId)
		throws Exception {

		try (PreparedStatement preparedStatement = connection.prepareStatement(
				"select 1 from PortletPreferences where ctCollectionId = 0 " +
					"and portletPreferencesId = ?")) {

			preparedStatement.setLong(1, portletPreferencesId);

			try (ResultSet resultSet = preparedStatement.executeQuery()) {
				return resultSet.next();
			}
		}
	}

	private void _process(
			String sql,
			UnsafeFunction<ResultSet, Object[], Exception> unsafeFunction,
			UnsafeConsumer<Object[], Exception> unsafeConsumer)
		throws Exception {

		if (DBManagerUtil.getDBType() != DBType.DB2) {
			processConcurrently(sql, unsafeFunction, unsafeConsumer, null);

			return;
		}

		try (Statement statement = connection.createStatement();

			ResultSet resultSet = statement.executeQuery(sql)) {

			while (resultSet.next()) {
				unsafeConsumer.accept(unsafeFunction.apply(resultSet));
			}
		}
	}

	private String _toXMLString(Map<String, PreferenceValues> preferenceMap) {
		if (preferenceMap.isEmpty()) {
			return PortletConstants.DEFAULT_PREFERENCES;
		}

		Element portletPreferencesElement = new Element(
			"portlet-preferences", false);

		for (Map.Entry<String, PreferenceValues> entry :
				preferenceMap.entrySet()) {

			Element preferenceElement = portletPreferencesElement.addElement(
				"preference");

			preferenceElement.addElement("name", entry.getKey());

			PreferenceValues preferenceValues = entry.getValue();

			for (PreferenceValue preferenceValue :
					preferenceValues._preferenceValues) {

				preferenceElement.addElement("value", preferenceValue._value);
			}

			if (!preferenceValues._readOnly) {
				continue;
			}

			preferenceElement.addElement("read-only", Boolean.TRUE);
		}

		return portletPreferencesElement.toXMLString();
	}

	private void _updatePortletPreferenceValues() throws Exception {
		StringBundler sb = new StringBundler(5);

		sb.append("select ctCollectionId, portletPreferencesId, companyId, ");
		sb.append("ownerId, ownerType, plid, portletId from ");
		sb.append("PortletPreferences");

		String whereClause = getUpdatePortletPreferencesWhereClause();

		if (Validator.isNotNull(whereClause)) {
			sb.append(" where ");
			sb.append(whereClause);
		}

		_process(
			sb.toString(),
			resultSet -> {
				long portletPreferencesId = resultSet.getLong(
					"portletPreferencesId");
				long companyId = resultSet.getLong("companyId");
				int ownerType = resultSet.getInt("ownerType");
				long plid = resultSet.getLong("plid");
				long ownerId = resultSet.getLong("ownerId");
				String portletId = resultSet.getString("portletId");
				long ctCollectionId = resultSet.getLong("ctCollectionId");

				return new Object[] {
					portletPreferencesId, companyId, ownerType, plid, ownerId,
					portletId, ctCollectionId
				};
			},
			values -> _updatePortletPreferenceValues(values));
	}

	private void _updatePortletPreferenceValues(Object[] values)
		throws Exception {

		long portletPreferencesId = (Long)values[0];
		long companyId = (Long)values[1];
		int ownerType = (Integer)values[2];
		long plid = (Long)values[3];
		long ownerId = (Long)values[4];

		if (companyId <= 0) {
			companyId = _getCompanyId(ownerType, ownerId, plid);

			if (companyId <= 0) {
				_deletePortletPreferences(portletPreferencesId, true);

				return;
			}

			_updatePortletPreferencesCompanyId(
				companyId, portletPreferencesId, true);
		}

		String portletId = (String)values[5];
		long ctCollectionId = (Long)values[6];

		if ((ctCollectionId != 0) &&
			_hasProductionPortletPreferences(portletPreferencesId)) {

			// Publications are upgraded with their production row so that both
			// read the values from before the upgrade

			return;
		}

		Map<Long, List<PreferenceValue>> preferenceValuesMap =
			_getPreferenceValuesMap(portletPreferencesId);

		List<PreferenceValue> productionPreferenceValues =
			preferenceValuesMap.remove(0L);

		if (productionPreferenceValues == null) {
			productionPreferenceValues = Collections.emptyList();
		}

		try (PreparedStatement preparedStatement1 =
				AutoBatchPreparedStatementUtil.concurrentAutoBatch(
					connection,
					StringBundler.concat(
						"insert into PortletPreferenceValue (mvccVersion, ",
						"ctCollectionId, portletPreferenceValueId, companyId, ",
						"portletPreferencesId, index_, largeValue, name, ",
						"readOnly, smallValue) values (0, ?, ?, ?, ?, ?, ?, ",
						"?, ?, ?)"));
			PreparedStatement preparedStatement2 =
				AutoBatchPreparedStatementUtil.concurrentAutoBatch(
					connection,
					StringBundler.concat(
						"update PortletPreferenceValue set index_ = ?, ",
						"largeValue = ?, name = ?, readOnly = ?, smallValue = ",
						"? where ctCollectionId = ? and ",
						"portletPreferenceValueId = ?"));
			PreparedStatement preparedStatement3 =
				AutoBatchPreparedStatementUtil.concurrentAutoBatch(
					connection,
					"delete from PortletPreferenceValue where ctCollectionId " +
						"= ? and portletPreferenceValueId = ?")) {

			Map<Long, PreferenceValue> renamedPreferenceValues = null;

			if (ctCollectionId == 0) {
				renamedPreferenceValues = _upgradePortletPreferenceValues(
					companyId, 0, ownerId, ownerType, plid, portletId,
					portletPreferencesId, preparedStatement1,
					preparedStatement2, preparedStatement3,
					productionPreferenceValues, Collections.emptyMap(),
					Collections.emptyList());
			}
			else {
				renamedPreferenceValues = Collections.emptyMap();
			}

			for (Map.Entry<Long, List<PreferenceValue>> entry :
					preferenceValuesMap.entrySet()) {

				_upgradePortletPreferenceValues(
					companyId, entry.getKey(), ownerId, ownerType, plid,
					portletId, portletPreferencesId, preparedStatement1,
					preparedStatement2, preparedStatement3,
					productionPreferenceValues, renamedPreferenceValues,
					entry.getValue());
			}

			preparedStatement1.executeBatch();

			preparedStatement2.executeBatch();

			preparedStatement3.executeBatch();
		}
	}

	private void _updatePortletPreferences() throws Exception {
		StringBundler sb = new StringBundler(5);

		sb.append("select portletPreferencesId, companyId, ownerId, ");
		sb.append("ownerType, plid, portletId, preferences from ");
		sb.append("PortletPreferences");

		String whereClause = getUpdatePortletPreferencesWhereClause();

		if (Validator.isNotNull(whereClause)) {
			sb.append(" where ");
			sb.append(whereClause);
		}

		_process(
			sb.toString(),
			resultSet -> {
				long portletPreferencesId = resultSet.getLong(
					"portletPreferencesId");
				long companyId = resultSet.getLong("companyId");
				int ownerType = resultSet.getInt("ownerType");
				long plid = resultSet.getLong("plid");
				long ownerId = resultSet.getLong("ownerId");
				String portletId = resultSet.getString("portletId");
				String preferences = resultSet.getString("preferences");

				return new Object[] {
					portletPreferencesId, companyId, ownerType, plid, ownerId,
					portletId, preferences
				};
			},
			values -> _updatePortletPreferences(values));
	}

	private void _updatePortletPreferences(Object[] values) throws Exception {
		long portletPreferencesId = (Long)values[0];
		long companyId = (Long)values[1];
		int ownerType = (Integer)values[2];
		long plid = (Long)values[3];
		long ownerId = (Long)values[4];

		if (companyId <= 0) {
			companyId = _getCompanyId(ownerType, ownerId, plid);

			if (companyId <= 0) {
				_deletePortletPreferences(portletPreferencesId, false);

				return;
			}

			_updatePortletPreferencesCompanyId(
				companyId, portletPreferencesId, false);
		}

		try (PreparedStatement preparedStatement = connection.prepareStatement(
				"update PortletPreferences set preferences = ? where " +
					"portletPreferencesId = ?")) {

			String portletId = (String)values[5];
			String preferences = (String)values[6];

			String newPreferences = upgradePreferences(
				companyId, ownerId, ownerType, plid, portletId, preferences);

			if (!preferences.equals(newPreferences)) {
				preparedStatement.setString(1, newPreferences);
				preparedStatement.setLong(2, portletPreferencesId);

				preparedStatement.executeUpdate();
			}
		}
	}

	private void _updatePortletPreferencesCompanyId(
			long companyId, long portletPreferencesId,
			boolean updatePortletPreferenceValue)
		throws Exception {

		try (PreparedStatement preparedStatement = connection.prepareStatement(
				"update PortletPreferences set companyId = ? where " +
					"portletPreferencesId = ?")) {

			preparedStatement.setLong(1, companyId);
			preparedStatement.setLong(2, portletPreferencesId);

			preparedStatement.executeUpdate();
		}

		if (updatePortletPreferenceValue) {
			try (PreparedStatement preparedStatement =
					connection.prepareStatement(
						"update PortletPreferenceValue set companyId = ? " +
							"where portletPreferencesId = ?")) {

				preparedStatement.setLong(1, companyId);
				preparedStatement.setLong(2, portletPreferencesId);

				preparedStatement.executeUpdate();
			}
		}
	}

	private Map<Long, PreferenceValue> _upgradePortletPreferenceValues(
			long companyId, long ctCollectionId, long ownerId, int ownerType,
			long plid, String portletId, long portletPreferencesId,
			PreparedStatement insertPreparedStatement,
			PreparedStatement updatePreparedStatement,
			PreparedStatement deletePreparedStatement,
			List<PreferenceValue> productionPreferenceValues,
			Map<Long, PreferenceValue> productionRenamedPreferenceValues,
			List<PreferenceValue> publicationPreferenceValues)
		throws Exception {

		Map<String, PreferenceValues> preferenceValuesMap =
			_getPreferenceValuesMap(
				productionPreferenceValues, publicationPreferenceValues);

		String preferences = _toXMLString(preferenceValuesMap);

		String newPreferences = upgradePreferences(
			companyId, ownerId, ownerType, plid, portletId, preferences);

		if (preferences.equals(newPreferences)) {
			return Collections.emptyMap();
		}

		PortletPreferences portletPreferences =
			PortletPreferencesFactoryUtil.fromDefaultXML(newPreferences);

		List<PreferenceValue> addedPreferenceValues = new ArrayList<>();
		List<PreferenceValue> removedPreferenceValues = new ArrayList<>();

		Map<String, String[]> newPreferenceMap = new TreeMap<>(
			portletPreferences.getMap());

		for (Map.Entry<String, String[]> entry : newPreferenceMap.entrySet()) {
			String[] values = entry.getValue();

			if (values == null) {
				continue;
			}

			String name = entry.getKey();

			boolean readOnly = portletPreferences.isReadOnly(name);

			List<PreferenceValue> oldPreferenceValues = Collections.emptyList();

			PreferenceValues preferenceValues = preferenceValuesMap.remove(
				name);

			if (preferenceValues != null) {
				oldPreferenceValues = preferenceValues._preferenceValues;
			}

			for (int i = 0; i < values.length; i++) {
				if (i >= oldPreferenceValues.size()) {
					addedPreferenceValues.add(
						new PreferenceValue(
							ctCollectionId, i, name, 0, readOnly, values[i]));

					continue;
				}

				PreferenceValue oldPreferenceValue = oldPreferenceValues.get(i);

				if ((oldPreferenceValue._ctCollectionId == ctCollectionId) &&
					(!Objects.equals(values[i], oldPreferenceValue._value) ||
					 (readOnly != preferenceValues._readOnly))) {

					_addUpdateBatch(
						ctCollectionId,
						oldPreferenceValue._portletPreferenceValueId,
						new PreferenceValue(
							ctCollectionId, oldPreferenceValue._index, name,
							oldPreferenceValue._portletPreferenceValueId,
							readOnly, values[i]),
						updatePreparedStatement);
				}
			}

			for (int i = values.length; i < oldPreferenceValues.size(); i++) {
				removedPreferenceValues.add(oldPreferenceValues.get(i));
			}
		}

		for (PreferenceValues preferenceValues : preferenceValuesMap.values()) {
			removedPreferenceValues.addAll(preferenceValues._preferenceValues);
		}

		// Reuse the rows of removed values for added values. A renamed
		// preference then keeps its primary key, which is what connects the row
		// of a publication to its production row and to its change tracking
		// entry.

		Set<Long> productionPortletPreferenceValueIds = new HashSet<>();

		if (ctCollectionId != 0) {
			for (PreferenceValue preferenceValue : productionPreferenceValues) {
				productionPortletPreferenceValueIds.add(
					preferenceValue._portletPreferenceValueId);
			}
		}

		Map<Long, PreferenceValue> renamedPreferenceValues = new HashMap<>();

		for (PreferenceValue removedPreferenceValue : removedPreferenceValues) {
			PreferenceValue productionRenamedPreferenceValue =
				productionRenamedPreferenceValues.get(
					removedPreferenceValue._portletPreferenceValueId);

			if (productionRenamedPreferenceValue == null) {
				continue;
			}

			for (PreferenceValue addedPreferenceValue : addedPreferenceValues) {
				if ((addedPreferenceValue._index ==
						productionRenamedPreferenceValue._index) &&
					Objects.equals(
						addedPreferenceValue._name,
						productionRenamedPreferenceValue._name)) {

					addedPreferenceValues.remove(addedPreferenceValue);

					renamedPreferenceValues.put(
						removedPreferenceValue._portletPreferenceValueId,
						addedPreferenceValue);

					break;
				}
			}
		}

		for (PreferenceValue removedPreferenceValue : removedPreferenceValues) {
			long portletPreferenceValueId =
				removedPreferenceValue._portletPreferenceValueId;

			if (!renamedPreferenceValues.containsKey(
					portletPreferenceValueId) &&
				!productionPortletPreferenceValueIds.contains(
					portletPreferenceValueId) &&
				!addedPreferenceValues.isEmpty()) {

				renamedPreferenceValues.put(
					portletPreferenceValueId, addedPreferenceValues.remove(0));
			}

			if (removedPreferenceValue._ctCollectionId != ctCollectionId) {
				continue;
			}

			PreferenceValue renamedPreferenceValue =
				renamedPreferenceValues.get(portletPreferenceValueId);

			if (renamedPreferenceValue != null) {
				_addUpdateBatch(
					ctCollectionId, portletPreferenceValueId,
					renamedPreferenceValue, updatePreparedStatement);

				continue;
			}

			deletePreparedStatement.setLong(1, ctCollectionId);
			deletePreparedStatement.setLong(2, portletPreferenceValueId);

			deletePreparedStatement.addBatch();

			if (ctCollectionId != 0) {
				_deleteCTEntry(ctCollectionId, portletPreferenceValueId);
			}
		}

		if (addedPreferenceValues.isEmpty() ||
			!productionPortletPreferenceValueIds.isEmpty()) {

			// The upgrade of the production row adds the same values

			return renamedPreferenceValues;
		}

		long batchCounter = increment(
			PortletPreferenceValue.class.getName(),
			addedPreferenceValues.size());

		batchCounter -= addedPreferenceValues.size();

		for (PreferenceValue addedPreferenceValue : addedPreferenceValues) {
			insertPreparedStatement.setLong(1, ctCollectionId);
			insertPreparedStatement.setLong(2, ++batchCounter);
			insertPreparedStatement.setLong(3, companyId);
			insertPreparedStatement.setLong(4, portletPreferencesId);
			insertPreparedStatement.setInt(5, addedPreferenceValue._index);
			insertPreparedStatement.setString(
				6, addedPreferenceValue._getLargeValue());
			insertPreparedStatement.setString(7, addedPreferenceValue._name);
			insertPreparedStatement.setBoolean(
				8, addedPreferenceValue._readOnly);
			insertPreparedStatement.setString(
				9, addedPreferenceValue._getSmallValue());

			insertPreparedStatement.addBatch();
		}

		return renamedPreferenceValues;
	}

	private static class PreferenceValue {

		private PreferenceValue(
			long ctCollectionId, int index, String name,
			long portletPreferenceValueId, boolean readOnly, String value) {

			_ctCollectionId = ctCollectionId;
			_index = index;
			_name = name;
			_portletPreferenceValueId = portletPreferenceValueId;
			_readOnly = readOnly;
			_value = value;
		}

		private String _getLargeValue() {
			if (_isLargeValue()) {
				return _value;
			}

			return null;
		}

		private String _getSmallValue() {
			if (_isLargeValue()) {
				return null;
			}

			return _value;
		}

		private boolean _isLargeValue() {
			int smallValueMaxLength = ModelHintsUtil.getMaxLength(
				PortletPreferenceValue.class.getName(), "smallValue");

			if ((_value != null) && (_value.length() > smallValueMaxLength)) {
				return true;
			}

			return false;
		}

		private final long _ctCollectionId;
		private final int _index;
		private final String _name;
		private final long _portletPreferenceValueId;
		private final boolean _readOnly;
		private final String _value;

	}

	private static class PreferenceValues {

		private final List<PreferenceValue> _preferenceValues =
			new ArrayList<>();
		private boolean _readOnly;

	}

}