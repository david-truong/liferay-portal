/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {render, screen} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import React from 'react';

import '@testing-library/jest-dom';

// eslint-disable-next-line @liferay/portal/no-cross-module-deep-import
import {checkAccessibility} from '@liferay/layout-js-components-web/test/__lib__/index';

import PublicationReview from '../../../../src/main/resources/META-INF/resources/publications/js/components/PublicationReview';

const DEFAULT_PROPS = {
	author: false,
	authorApprovalAllowed: true,
	canReview: true,
	namespace: '_portlet_',
	requiredApprovalsCount: 2,
	reviewState: {
		approvalsCount: 0,
		changesRequested: false,
		reviews: [],
	},
	reviewURL: 'http://localhost/review',
};

describe('PublicationReview', () => {
	it('adds an approval to the review history', async () => {
		render(<PublicationReview {...DEFAULT_PROPS} />);

		expect(
			screen.getByText('this-publication-has-no-reviews-yet')
		).toBeInTheDocument();

		fetch.mockResponseOnce(
			JSON.stringify({
				approvalsCount: 1,
				changesRequested: false,
				reviews: [
					{
						comment: 'Looks good',
						createDate: '2026-12-20 10:00',
						outdated: false,
						timeDescription: 'now',
						type: 'approved',
						userName: 'Test Reviewer',
					},
				],
			})
		);

		await userEvent.type(screen.getByLabelText('comment'), 'Looks good');
		await userEvent.click(screen.getByRole('button', {name: 'approve'}));

		expect(await screen.findByText('Test Reviewer')).toBeInTheDocument();
		expect(screen.getByText('approved')).toBeInTheDocument();
		expect(screen.getByText('Looks good')).toBeInTheDocument();
		expect(screen.getByLabelText('comment')).toHaveValue('');

		const formData = fetch.mock.calls[0][1].body;

		expect(formData.get('_portlet_comment')).toBe('Looks good');
		expect(formData.get('_portlet_type')).toBe('1');
	});

	it('disables approving for authors when author approval is not allowed', () => {
		render(
			<PublicationReview
				{...DEFAULT_PROPS}
				author={true}
				authorApprovalAllowed={false}
			/>
		);

		expect(screen.getByRole('button', {name: 'approve'})).toBeDisabled();
		expect(
			screen.getByRole('button', {name: 'request-changes'})
		).toBeEnabled();
		expect(
			screen.getByText(
				'you-cannot-approve-a-publication-that-contains-your-own-changes'
			)
		).toBeInTheDocument();
	});

	it('has no accessibility violations', async () => {
		const {container} = render(<PublicationReview {...DEFAULT_PROPS} />);

		await checkAccessibility({bestPractices: true, context: container});
	});

	it('hides the review actions from users who cannot review', () => {
		render(<PublicationReview {...DEFAULT_PROPS} canReview={false} />);

		expect(
			screen.queryByRole('button', {name: 'approve'})
		).not.toBeInTheDocument();
		expect(
			screen.queryByRole('button', {name: 'request-changes'})
		).not.toBeInTheDocument();
	});

	it('marks outdated reviews and requested changes', () => {
		render(
			<PublicationReview
				{...DEFAULT_PROPS}
				reviewState={{
					approvalsCount: 0,
					changesRequested: true,
					reviews: [
						{
							comment: '',
							createDate: '2026-12-20 10:00',
							outdated: false,
							timeDescription: 'now',
							type: 'changes-requested',
							userName: 'Second Reviewer',
						},
						{
							comment: '',
							createDate: '2026-12-19 10:00',
							outdated: true,
							timeDescription: '1 day ago',
							type: 'approved',
							userName: 'First Reviewer',
						},
					],
				}}
			/>
		);

		expect(screen.getAllByText('changes-requested')).toHaveLength(2);
		expect(screen.getByText('outdated')).toBeInTheDocument();
		expect(screen.getByText('x-of-x-approvals')).toBeInTheDocument();
	});

	it('shows the error returned by the server', async () => {
		render(<PublicationReview {...DEFAULT_PROPS} />);

		fetch.mockResponseOnce(
			JSON.stringify({
				errorMessage:
					'publications-can-only-be-reviewed-while-they-are-in-progress',
			})
		);

		await userEvent.click(
			screen.getByRole('button', {name: 'request-changes'})
		);

		expect(
			await screen.findByText(
				'publications-can-only-be-reviewed-while-they-are-in-progress'
			)
		).toBeInTheDocument();
		expect(
			screen.getByText('this-publication-has-no-reviews-yet')
		).toBeInTheDocument();
	});
});
