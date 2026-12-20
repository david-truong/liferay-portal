/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

// eslint-disable-next-line @liferay/portal/no-cross-module-deep-import
import {checkAccessibility} from '@liferay/layout-js-components-web/test/__lib__/index';

import '@testing-library/jest-dom';
import {render, screen, waitFor, within} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {navigate} from 'frontend-js-web';
import React from 'react';

import ChangeTrackingRevertView from '../../src/main/resources/META-INF/resources/publications/js/views/ChangeTrackingRevertView';

jest.mock('frontend-js-web', () => ({
	...jest.requireActual('frontend-js-web'),
	navigate: jest.fn(),
}));

const CHANGES = [
	{
		changeType: 1,
		conflict: false,
		ctEntryId: 1,
		hideable: false,
		modelKey: '100-1',
		siteName: 'Site B',
		title: 'Article B',
		typeName: 'Web Content Article',
	},
	{
		changeType: 2,
		conflict: true,
		ctEntryId: 2,
		hideable: false,
		modelKey: '200-2',
		siteName: 'Site A',
		title: 'Page A',
		typeName: 'Page',
	},
	{
		changeType: 0,
		conflict: false,
		ctEntryId: 3,
		hideable: true,
		modelKey: '300-3',
		siteName: 'Site A',
		title: 'System Entry',
		typeName: 'Portlet Preferences',
	},
];

const CONFLICTS = [
	{
		ctCollectionId: 20,
		ctCollectionName: 'Later Publication',
		modelKey: '200-2',
		timeDescription: '2 Days',
		viewURL: 'http://localhost/view-later-publication',
	},
];

const DEFAULT_PROPS = {
	changes: CHANGES,
	conflicts: [],
	ctCollectionId: 10,
	defaultName: 'Revert "Publication"',
	errorMessage: null,
	namespace: '_namespace_',
	redirect: 'http://localhost/redirect',
	revertURL: 'http://localhost/revert',
};

const renderComponent = (props) =>
	render(<ChangeTrackingRevertView {...DEFAULT_PROPS} {...props} />);

describe('ChangeTrackingRevertView', () => {
	beforeEach(() => {
		jest.clearAllMocks();
	});

	it('blocks the revert until conflicts with later publications are confirmed', async () => {
		renderComponent({conflicts: CONFLICTS});

		expect(
			screen.getByText('later-publications-changed-x-of-these-items')
		).toBeInTheDocument();
		expect(
			screen.getByRole('link', {name: 'review-changes'})
		).toHaveAttribute('href', 'http://localhost/view-later-publication');
		expect(
			screen.getByTitle('this-item-was-changed-by-a-later-publication')
		).toBeInTheDocument();

		const revertButton = screen.getByRole('button', {
			name: 'revert-and-publish',
		});

		expect(revertButton).toBeDisabled();

		await userEvent.click(
			screen.getByLabelText(
				'i-understand-that-reverting-overwrites-these-changes'
			)
		);

		expect(revertButton).toBeEnabled();
	});

	it('creates the revert as a publication for review', async () => {
		fetch.mockResponseOnce(
			JSON.stringify({
				ctCollectionId: '30',
				redirect: true,
				revertedRedirectURL: 'http://localhost/view-changes',
			})
		);

		renderComponent();

		await userEvent.click(
			screen.getByLabelText(
				'create-the-revert-as-a-publication-to-review-before-publishing'
			)
		);
		await userEvent.click(
			screen.getByRole('button', {name: 'revert-and-create-publication'})
		);

		await waitFor(() =>
			expect(navigate).toHaveBeenCalledWith(
				'http://localhost/view-changes'
			)
		);

		const [url, {body}] = fetch.mock.calls[0];

		expect(body.get('_namespace_confirmConflicts')).toBe('false');
		expect(body.get('_namespace_ctCollectionId')).toBe('10');
		expect(body.get('_namespace_name')).toBe('Revert "Publication"');
		expect(body.get('_namespace_publishTime')).toBe('later');
		expect(url).toBe('http://localhost/revert');
	});

	it('has no accessibility violations', async () => {
		const {container} = renderComponent({conflicts: CONFLICTS});

		await checkAccessibility({bestPractices: true, context: container});
	});

	it('publishes the revert immediately by default', async () => {
		fetch.mockResponseOnce(
			JSON.stringify({
				ctCollectionId: '30',
				redirect: true,
				revertedRedirectURL: 'http://localhost/view-history',
			})
		);

		renderComponent();

		await userEvent.click(
			screen.getByRole('button', {name: 'revert-and-publish'})
		);

		await waitFor(() =>
			expect(navigate).toHaveBeenCalledWith(
				'http://localhost/view-history'
			)
		);

		const [, {body}] = fetch.mock.calls[0];

		expect(body.get('_namespace_publishTime')).toBe('now');
	});

	it('shows the changes grouped by site and type', async () => {
		renderComponent();

		const [siteATable, siteBTable] = screen.getAllByRole('table');

		expect(screen.getByText('Site A')).toBeInTheDocument();
		expect(screen.getByText('Site B')).toBeInTheDocument();
		expect(within(siteATable).getByText('Page A')).toBeInTheDocument();
		expect(within(siteATable).getByText('modified')).toBeInTheDocument();
		expect(
			within(siteATable).queryByText('System Entry')
		).not.toBeInTheDocument();
		expect(within(siteBTable).getByText('Article B')).toBeInTheDocument();
		expect(within(siteBTable).getByText('deleted')).toBeInTheDocument();
		expect(
			within(siteBTable).getByText('Web Content Article')
		).toBeInTheDocument();

		await userEvent.click(screen.getByLabelText('show-all-items'));

		expect(screen.getByText('System Entry')).toBeInTheDocument();
		expect(screen.getByText('added')).toBeInTheDocument();
	});

	it('shows the error message from the server', async () => {
		fetch.mockResponseOnce(
			JSON.stringify({
				errorMessage: 'failed-to-revert-publication',
			})
		);

		renderComponent();

		await userEvent.click(
			screen.getByRole('button', {name: 'revert-and-publish'})
		);

		expect(
			await screen.findByText('failed-to-revert-publication')
		).toBeInTheDocument();
		expect(navigate).not.toHaveBeenCalled();
		expect(
			screen.getByRole('button', {name: 'revert-and-publish'})
		).toBeEnabled();
	});

	it('shows why the publication cannot be reverted', () => {
		renderComponent({
			errorMessage:
				'unable-to-revert-x-because-it-is-out-of-date-with-the-current-release',
		});

		expect(
			screen.getByText(
				'unable-to-revert-x-because-it-is-out-of-date-with-the-current-release'
			)
		).toBeInTheDocument();
		expect(
			screen.queryByRole('button', {name: 'revert-and-publish'})
		).not.toBeInTheDocument();
	});
});
