/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2025-06
 */

import '@testing-library/jest-dom';
import {render, screen, waitFor} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {navigate} from 'frontend-js-web';
import React from 'react';

import ChangeTrackingSplitView from '../../../../src/main/resources/META-INF/resources/publications/js/views/ChangeTrackingSplitView';

jest.mock('frontend-js-web', () => ({
	...jest.requireActual('frontend-js-web'),
	navigate: jest.fn(),
}));

const COMPONENTS = [
	{
		ctEntryIds: [1, 2],
		hasConflicts: false,
		id: '0',
		siteCounts: {10: 2},
		titles: ['Article 1', 'Image 1'],
		typeCounts: {100: 2},
		userCounts: {1000: 2},
	},
	{
		ctEntryIds: [3],
		hasConflicts: true,
		id: '1',
		siteCounts: {20: 1},
		titles: ['Article 2'],
		typeCounts: {100: 1},
		userCounts: {1000: 1},
	},
	{
		ctEntryIds: [4, 5],
		hasConflicts: false,
		id: '2',
		siteCounts: {10: 1, 20: 1},
		titles: ['Page 1', 'Article 3'],
		typeCounts: {100: 2},
		userCounts: {1000: 2},
	},
];

const NAMESPACE = '_portlet_';

const DEFAULT_PROPS = {
	components: COMPONENTS,
	ctCollectionName: 'Spring Campaign',
	nameMaxLength: 75,
	namespace: NAMESPACE,
	redirect: 'http://localhost/review',
	siteNames: {10: 'Site A', 20: 'Site B'},
	splitURL: 'http://localhost/split',
	typeNames: {100: 'Web Content Article'},
	userNames: {1000: 'Test Test'},
};

const renderComponent = (props = {}) =>
	render(<ChangeTrackingSplitView {...DEFAULT_PROPS} {...props} />);

const goToReview = async () => {
	renderComponent();

	await userEvent.click(screen.getByRole('button', {name: 'next'}));
};

describe('ChangeTrackingSplitView', () => {
	beforeEach(() => {
		jest.clearAllMocks();
	});

	it('explains that a publication with one set of changes cannot be split', () => {
		renderComponent({components: [COMPONENTS[0]]});

		expect(
			screen.getByText(
				'this-publication-cannot-be-split-because-all-of-its-changes-depend-on-each-other'
			)
		).toBeInTheDocument();
		expect(
			screen.queryByRole('button', {name: 'next'})
		).not.toBeInTheDocument();
	});

	it('groups changes by site and keeps the group with conflicts', async () => {
		await goToReview();

		expect(
			screen.getByRole('heading', {name: /Site A/})
		).toBeInTheDocument();
		expect(
			screen.getByRole('heading', {name: /Site B/})
		).toBeInTheDocument();

		const radios = screen.getAllByRole('radio');

		expect(radios[0]).not.toBeChecked();
		expect(radios[1]).toBeChecked();

		expect(screen.getByLabelText('new-publication-name')).toHaveValue(
			'Spring Campaign - Site A'
		);
	});

	it('shows which changes are kept together because of dependencies', async () => {
		await goToReview();

		expect(
			screen.getByText('kept-together-because-of-dependencies')
		).toBeInTheDocument();
	});

	it('prevents moving a group with conflicts', async () => {
		await goToReview();

		await userEvent.click(screen.getAllByRole('radio')[0]);

		expect(
			screen.getByText(
				'changes-that-conflict-with-production-cannot-be-moved-to-a-new-publication'
			)
		).toBeInTheDocument();
		expect(screen.getByRole('button', {name: 'split'})).toBeDisabled();
	});

	it('moves a set of changes to another group', async () => {
		fetch.mockResponseOnce(
			JSON.stringify({redirectURL: 'http://localhost/summary'})
		);

		await goToReview();

		await userEvent.selectOptions(screen.getAllByRole('combobox')[0], '20');

		await userEvent.click(screen.getByRole('button', {name: 'split'}));

		await waitFor(() => expect(navigate).toHaveBeenCalled());

		const [, {body}] = fetch.mock.calls[0];

		expect(JSON.parse(body.get(`${NAMESPACE}groups`))).toEqual([
			{ctEntryIds: [4, 5], name: 'Spring Campaign - Site A'},
		]);
	});

	it('submits the groups to move and opens the summary', async () => {
		fetch.mockResponseOnce(
			JSON.stringify({redirectURL: 'http://localhost/summary'})
		);

		await goToReview();

		await userEvent.click(screen.getByRole('button', {name: 'split'}));

		await waitFor(() =>
			expect(navigate).toHaveBeenCalledWith('http://localhost/summary')
		);

		const [url, {body}] = fetch.mock.calls[0];

		expect(url).toBe('http://localhost/split');
		expect(body.get(`${NAMESPACE}copyCollaborators`)).toBe('true');
		expect(JSON.parse(body.get(`${NAMESPACE}groups`))).toEqual([
			{ctEntryIds: [1, 2, 4, 5], name: 'Spring Campaign - Site A'},
		]);
	});

	it('shows the error returned by the server', async () => {
		fetch.mockResponseOnce(JSON.stringify({errorMessage: 'Split failed'}));

		await goToReview();

		await userEvent.click(screen.getByRole('button', {name: 'split'}));

		expect(await screen.findByText('Split failed')).toBeInTheDocument();
		expect(navigate).not.toHaveBeenCalled();
	});
});
