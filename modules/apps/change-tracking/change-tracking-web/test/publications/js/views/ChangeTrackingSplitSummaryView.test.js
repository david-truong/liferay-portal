/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2025-06
 */

import '@testing-library/jest-dom';
import {act, render, screen} from '@testing-library/react';
import React from 'react';

import ChangeTrackingSplitSummaryView from '../../../../src/main/resources/META-INF/resources/publications/js/views/ChangeTrackingSplitSummaryView';

const DEFAULT_PROPS = {
	ctCollectionName: 'Spring Campaign',
	getStatusURL: 'http://localhost/status',
	reviewURL: 'http://localhost/review',
};

const RESULTS = [
	{
		ctCollectionId: 2,
		ctEntriesCount: 2,
		name: 'Spring Campaign - Site A',
		publishURL: 'http://localhost/publish',
		reviewURL: 'http://localhost/review-new',
	},
	{
		ctEntriesCount: 1,
		error: 'conflict',
		errorMessage: 'The changes conflict with production.',
		name: 'Spring Campaign - Site B',
	},
];

describe('ChangeTrackingSplitSummaryView', () => {
	it('lists the new publications and the groups that failed', async () => {
		fetch.mockResponseOnce(
			JSON.stringify({results: RESULTS, status: 'successful'})
		);

		render(<ChangeTrackingSplitSummaryView {...DEFAULT_PROPS} />);

		expect(
			await screen.findByText('Spring Campaign - Site A')
		).toBeInTheDocument();

		expect(
			screen.getByRole('link', {name: 'review-changes'})
		).toHaveAttribute('href', 'http://localhost/review-new');
		expect(screen.getByRole('link', {name: 'publish'})).toHaveAttribute(
			'href',
			'http://localhost/publish'
		);
		expect(
			screen.getByText('The changes conflict with production.')
		).toBeInTheDocument();
		expect(
			screen.getByRole('link', {
				name: 'review-the-remaining-changes-in-x',
			})
		).toHaveAttribute('href', 'http://localhost/review');
	});

	it('keeps checking the status until the split finishes', async () => {
		jest.useFakeTimers();

		fetch
			.mockResponseOnce(JSON.stringify({status: 'in-progress'}))
			.mockResponseOnce(
				JSON.stringify({results: RESULTS, status: 'successful'})
			);

		render(<ChangeTrackingSplitSummaryView {...DEFAULT_PROPS} />);

		expect(
			await screen.findByText('the-new-publications-are-being-created')
		).toBeInTheDocument();

		await act(async () => {
			jest.advanceTimersByTime(2000);
		});

		expect(
			await screen.findByText('Spring Campaign - Site A')
		).toBeInTheDocument();
		expect(fetch).toHaveBeenCalledTimes(2);

		jest.useRealTimers();
	});

	it('shows an error when the split fails', async () => {
		fetch.mockResponseOnce(
			JSON.stringify({errorMessage: 'Split failed', status: 'failed'})
		);

		render(<ChangeTrackingSplitSummaryView {...DEFAULT_PROPS} />);

		expect(await screen.findByText('Split failed')).toBeInTheDocument();
	});
});
