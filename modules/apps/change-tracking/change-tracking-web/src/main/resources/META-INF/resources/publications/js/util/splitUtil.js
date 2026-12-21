/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2025-06
 */

import {sub} from 'frontend-js-web';

export const GROUP_BY_AUTHOR = 'author';
export const GROUP_BY_CONFLICT = 'conflict';
export const GROUP_BY_MANUAL = 'manual';
export const GROUP_BY_SITE = 'site';
export const GROUP_BY_TYPE = 'type';

const CONFLICT_KEY = 'conflict';
const NO_CONFLICT_KEY = 'no-conflict';

function getCounts(component, groupBy) {
	if (groupBy === GROUP_BY_AUTHOR) {
		return component.userCounts;
	}

	if (groupBy === GROUP_BY_CONFLICT) {
		return {
			[component.hasConflicts ? CONFLICT_KEY : NO_CONFLICT_KEY]:
				component.ctEntryIds.length,
		};
	}

	if (groupBy === GROUP_BY_SITE) {
		return component.siteCounts;
	}

	if (groupBy === GROUP_BY_TYPE) {
		return component.typeCounts;
	}

	return {[`${GROUP_BY_MANUAL}-0`]: component.ctEntryIds.length};
}

export function getComponentGroupKey(component, groupBy) {
	const counts = getCounts(component, groupBy);

	return Object.keys(counts).reduce((groupKey, key) =>
		counts[key] > counts[groupKey] ? key : groupKey
	);
}

export function getGroupLabel(
	groupKey,
	groupBy,
	{siteNames = {}, typeNames = {}, userNames = {}}
) {
	if (groupBy === GROUP_BY_AUTHOR) {
		return userNames[groupKey] || groupKey;
	}

	if (groupBy === GROUP_BY_CONFLICT) {
		return groupKey === CONFLICT_KEY
			? Liferay.Language.get('changes-with-conflicts')
			: Liferay.Language.get('changes-without-conflicts');
	}

	if (groupBy === GROUP_BY_SITE) {
		return siteNames[groupKey] || groupKey;
	}

	if (groupBy === GROUP_BY_TYPE) {
		return typeNames[groupKey] || groupKey;
	}

	return sub(
		Liferay.Language.get('group-x'),
		Number(groupKey.substring(GROUP_BY_MANUAL.length + 1)) + 1
	);
}

export function getGroupSummary(group, componentsById) {
	return group.componentIds.reduce(
		(summary, componentId) => {
			const component = componentsById[componentId];

			return {
				ctEntriesCount:
					summary.ctEntriesCount + component.ctEntryIds.length,
				hasConflicts: summary.hasConflicts || component.hasConflicts,
			};
		},
		{ctEntriesCount: 0, hasConflicts: false}
	);
}

export function getDefaultKeptGroupKey(groups, componentsById) {
	let keptGroup = null;
	let keptGroupSummary = null;

	for (const group of groups) {
		const groupSummary = getGroupSummary(group, componentsById);

		if (
			!keptGroup ||
			(groupSummary.hasConflicts && !keptGroupSummary.hasConflicts) ||
			(groupSummary.hasConflicts === keptGroupSummary.hasConflicts &&
				groupSummary.ctEntriesCount > keptGroupSummary.ctEntriesCount)
		) {
			keptGroup = group;
			keptGroupSummary = groupSummary;
		}
	}

	return keptGroup ? keptGroup.key : null;
}

export function groupComponents(components, groupBy) {
	const groups = [];
	const groupsByKey = {};

	for (const component of components) {
		const groupKey = getComponentGroupKey(component, groupBy);

		let group = groupsByKey[groupKey];

		if (!group) {
			group = {componentIds: [], key: groupKey};

			groups.push(group);

			groupsByKey[groupKey] = group;
		}

		group.componentIds.push(component.id);
	}

	return groups;
}

export function isSpanning(component, groupBy) {
	if (groupBy === GROUP_BY_CONFLICT || groupBy === GROUP_BY_MANUAL) {
		return false;
	}

	return Object.keys(getCounts(component, groupBy)).length > 1;
}

export function truncate(value, maxLength) {
	if (value.length <= maxLength) {
		return value;
	}

	return value.substring(0, maxLength);
}
