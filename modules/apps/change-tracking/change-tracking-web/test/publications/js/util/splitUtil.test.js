/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2025-06
 */

import {
	GROUP_BY_CONFLICT,
	GROUP_BY_MANUAL,
	GROUP_BY_SITE,
	GROUP_BY_TYPE,
	getComponentGroupKey,
	getDefaultKeptGroupKey,
	getGroupLabel,
	getGroupSummary,
	groupComponents,
	isSpanning,
	truncate,
} from '../../../../src/main/resources/META-INF/resources/publications/js/util/splitUtil';

const COMPONENTS = [
	{
		ctEntryIds: [1, 2],
		hasConflicts: false,
		id: '0',
		siteCounts: {10: 2},
		titles: ['Article 1', 'Image 1'],
		typeCounts: {100: 1, 200: 1},
		userCounts: {1000: 2},
	},
	{
		ctEntryIds: [3],
		hasConflicts: true,
		id: '1',
		siteCounts: {20: 1},
		titles: ['Article 2'],
		typeCounts: {100: 1},
		userCounts: {2000: 1},
	},
	{
		ctEntryIds: [4, 5, 6],
		hasConflicts: false,
		id: '2',
		siteCounts: {10: 1, 20: 2},
		titles: ['Page 1', 'Article 3', 'Article 4'],
		typeCounts: {100: 2, 300: 1},
		userCounts: {1000: 3},
	},
];

const COMPONENTS_BY_ID = Object.fromEntries(
	COMPONENTS.map((component) => [component.id, component])
);

describe('splitUtil', () => {
	it('assigns a component to the value holding most of its changes', () => {
		expect(getComponentGroupKey(COMPONENTS[2], GROUP_BY_SITE)).toBe('20');
		expect(getComponentGroupKey(COMPONENTS[2], GROUP_BY_TYPE)).toBe('100');
	});

	it('never splits a component across groups', () => {
		const groups = groupComponents(COMPONENTS, GROUP_BY_SITE);

		expect(groups).toEqual([
			{componentIds: ['0'], key: '10'},
			{componentIds: ['1', '2'], key: '20'},
		]);
	});

	it('groups components by conflict status', () => {
		const groups = groupComponents(COMPONENTS, GROUP_BY_CONFLICT);

		expect(groups).toEqual([
			{componentIds: ['0', '2'], key: 'no-conflict'},
			{componentIds: ['1'], key: 'conflict'},
		]);
	});

	it('puts every component in one group when grouping manually', () => {
		const groups = groupComponents(COMPONENTS, GROUP_BY_MANUAL);

		expect(groups).toHaveLength(1);
		expect(groups[0].componentIds).toEqual(['0', '1', '2']);
	});

	it('marks components that span more than one group value', () => {
		expect(isSpanning(COMPONENTS[0], GROUP_BY_SITE)).toBe(false);
		expect(isSpanning(COMPONENTS[2], GROUP_BY_SITE)).toBe(true);
		expect(isSpanning(COMPONENTS[2], GROUP_BY_CONFLICT)).toBe(false);
	});

	it('summarizes the changes and conflicts of a group', () => {
		expect(
			getGroupSummary({componentIds: ['1', '2']}, COMPONENTS_BY_ID)
		).toEqual({ctEntriesCount: 4, hasConflicts: true});
	});

	it('keeps the group with conflicts in the source publication', () => {
		const groups = groupComponents(COMPONENTS, GROUP_BY_CONFLICT);

		expect(getDefaultKeptGroupKey(groups, COMPONENTS_BY_ID)).toBe(
			'conflict'
		);
	});

	it('keeps the largest group when no group has conflicts', () => {
		const groups = groupComponents(
			[COMPONENTS[0], COMPONENTS[2]],
			GROUP_BY_SITE
		);

		expect(getDefaultKeptGroupKey(groups, COMPONENTS_BY_ID)).toBe('20');
	});

	it('labels groups with the names of their values', () => {
		expect(
			getGroupLabel('10', GROUP_BY_SITE, {siteNames: {10: 'Site A'}})
		).toBe('Site A');
		expect(
			getGroupLabel('100', GROUP_BY_TYPE, {typeNames: {100: 'Article'}})
		).toBe('Article');
	});

	it('truncates names to the maximum length', () => {
		expect(truncate('Publication', 4)).toBe('Publ');
		expect(truncate('Pub', 4)).toBe('Pub');
	});
});
