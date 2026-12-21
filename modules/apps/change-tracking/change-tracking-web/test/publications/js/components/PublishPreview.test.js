/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

// eslint-disable-next-line @liferay/portal/no-cross-module-deep-import
import {checkAccessibility} from '@liferay/layout-js-components-web/test/__lib__/index';
import {render, screen, within} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import React from 'react';

import '@testing-library/jest-dom';

import PublishPreview from '../../../../src/main/resources/META-INF/resources/publications/js/components/PublishPreview';

const PUBLISH_PREVIEW = {
	changeCounts: [
		{
			additionCount: 2,
			deletionCount: 1,
			href: 'http://localhost/view-changes-pages',
			modificationCount: 3,
			siteName: 'Site A',
			typeName: 'Page',
		},
		{
			additionCount: 0,
			deletionCount: 0,
			href: 'http://localhost/view-changes-web-content',
			modificationCount: 4,
			siteName: 'Site B',
			typeName: 'Web Content Article',
		},
	],
	conflicts: [
		{
			conflictDescription: 'Duplicate Friendly Page URL',
			resolutionDescription: 'The friendly URL was renamed.',
			resolved: true,
			title: 'Home',
			typeName: 'Friendly URL',
		},
		{
			conflictDescription: 'Modification Conflict',
			resolutionDescription:
				'The conflict cannot be automatically resolved.',
			resolved: false,
			title: 'Welcome',
			typeName: 'Web Content Article',
		},
	],
	friendlyURLChanges: [
		{
			automaticallyResolved: true,
			language: 'Spanish (Spain)',
			pageName: 'Home',
			productionFriendlyURL: null,
			publicationFriendlyURL: '/inicio-1',
			siteName: 'Site A',
		},
	],
	latestCTSchemaVersion: true,
	pages: [{name: 'Home', siteName: 'Site A'}],
};

const PUBLISH_PREVIEW_URL = 'http://localhost/publish-preview';

const renderComponent = () =>
	render(<PublishPreview publishPreviewURL={PUBLISH_PREVIEW_URL} />);

describe('PublishPreview', () => {
	it('has no accessibility violations', async () => {
		fetch.mockResponseOnce(JSON.stringify(PUBLISH_PREVIEW));

		const {container} = renderComponent();

		await userEvent.click(
			screen.getByRole('button', {name: 'preview-publish'})
		);

		await screen.findByRole('heading', {name: 'changes'});

		await checkAccessibility({bestPractices: true, context: container});
	});

	it('renders the publish preview report', async () => {
		fetch.mockResponseOnce(JSON.stringify(PUBLISH_PREVIEW));

		renderComponent();

		expect(fetch).not.toHaveBeenCalled();

		await userEvent.click(
			screen.getByRole('button', {name: 'preview-publish'})
		);

		await screen.findByRole('heading', {name: 'changes'});

		expect(fetch).toHaveBeenCalledWith(
			expect.stringContaining(PUBLISH_PREVIEW_URL),
			expect.anything()
		);

		const [changeCountsTable, friendlyURLChangesTable] =
			screen.getAllByRole('table');

		const changeCountsRows = within(changeCountsTable).getAllByRole('row');

		expect(changeCountsRows).toHaveLength(4);
		expect(
			within(changeCountsRows[1]).getByRole('link', {name: 'Page'})
		).toHaveAttribute('href', 'http://localhost/view-changes-pages');
		expect(changeCountsRows[1]).toHaveTextContent('Site APage231');
		expect(changeCountsRows[3]).toHaveTextContent('total271');

		expect(friendlyURLChangesTable).toHaveTextContent(
			'HomeSite ASpanish (Spain)none/inicio-1automatically-resolved'
		);

		expect(
			screen
				.getAllByRole('listitem')
				.map((listItem) => listItem.textContent)
		).toEqual(['Site A', 'Site B', 'Home (Site A)']);
		expect(screen.getByText('up-to-date')).toBeInTheDocument();

		expect(
			screen.getByRole('heading', {name: 'needs-manual-resolution (1)'})
		).toBeInTheDocument();
		expect(
			screen.getByText('The conflict cannot be automatically resolved.')
		).toBeInTheDocument();
		expect(
			screen.getByRole('heading', {name: 'automatically-resolved (1)'})
		).toBeInTheDocument();
		expect(
			screen.getByText('The friendly URL was renamed.')
		).toBeInTheDocument();
	});

	it('renders an empty publish preview report', async () => {
		fetch.mockResponseOnce(
			JSON.stringify({
				changeCounts: [],
				conflicts: [],
				friendlyURLChanges: [],
				latestCTSchemaVersion: false,
				pages: [],
			})
		);

		renderComponent();

		await userEvent.click(
			screen.getByRole('button', {name: 'preview-publish'})
		);

		await screen.findByRole('heading', {name: 'changes'});

		expect(screen.getAllByText('no-conflicts-were-found')).toHaveLength(2);
		expect(screen.getByText('no-changes-were-found')).toBeInTheDocument();
		expect(
			screen.getByText('no-friendly-urls-will-change')
		).toBeInTheDocument();
		expect(screen.getByText('out-of-date')).toBeInTheDocument();
		expect(screen.queryByRole('table')).not.toBeInTheDocument();
	});

	it('renders an error when the publish preview cannot be loaded', async () => {
		fetch.mockRejectOnce(new Error('Network error'));

		renderComponent();

		await userEvent.click(
			screen.getByRole('button', {name: 'preview-publish'})
		);

		expect(
			await screen.findByText('an-unexpected-error-occurred')
		).toBeInTheDocument();
		expect(
			screen.queryByRole('heading', {name: 'changes'})
		).not.toBeInTheDocument();
	});
});
