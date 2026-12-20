/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import {render, screen} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import React, {useState} from 'react';

import '@testing-library/jest-dom';

// eslint-disable-next-line @liferay/portal/no-cross-module-deep-import
import {checkAccessibility} from '@liferay/layout-js-components-web/test/__lib__/index';

import ReviewRulesFields, {
	getReviewRulesFormData,
} from '../../../../../src/main/resources/META-INF/resources/publications/js/components/form/ReviewRulesFields';

const INHERITED = {
	authorApprovalAllowed: true,
	authorPublishAllowed: false,
	requiredApprovalsCount: 1,
};

function ReviewRulesFieldsWrapper({onChange, values}) {
	const [currentValues, setCurrentValues] = useState(values);

	return (
		<ReviewRulesFields
			inherited={INHERITED}
			namespace="_portlet_"
			onChange={(newValues) => {
				setCurrentValues(newValues);
				onChange(newValues);
			}}
			values={currentValues}
		/>
	);
}

describe('ReviewRulesFields', () => {
	it('has no accessibility violations', async () => {
		const {container} = render(
			<ReviewRulesFieldsWrapper
				onChange={jest.fn()}
				values={{
					authorApprovalAllowed: '',
					authorPublishAllowed: '',
					requiredApprovalsCount: '',
				}}
			/>
		);

		await checkAccessibility({bestPractices: true, context: container});
	});

	it('overrides the inherited review rules', async () => {
		const onChange = jest.fn();

		render(
			<ReviewRulesFieldsWrapper
				onChange={onChange}
				values={{
					authorApprovalAllowed: '',
					authorPublishAllowed: '',
					requiredApprovalsCount: '',
				}}
			/>
		);

		await userEvent.type(
			screen.getByLabelText('required-approvals-count'),
			'3'
		);
		await userEvent.selectOptions(
			screen.getByLabelText(
				'allow-authors-to-approve-their-own-publications'
			),
			'false'
		);

		expect(onChange).toHaveBeenLastCalledWith({
			authorApprovalAllowed: 'false',
			authorPublishAllowed: '',
			requiredApprovalsCount: '3',
		});
		expect(
			screen.getByLabelText(
				'allow-authors-to-publish-their-own-publications'
			)
		).toHaveValue('');
	});

	it('shows the current overrides', () => {
		render(
			<ReviewRulesFieldsWrapper
				onChange={jest.fn()}
				values={{
					authorApprovalAllowed: 'true',
					authorPublishAllowed: 'false',
					requiredApprovalsCount: '2',
				}}
			/>
		);

		expect(
			screen.getByLabelText('required-approvals-count')
		).toHaveValue(2);
		expect(
			screen.getByLabelText(
				'allow-authors-to-approve-their-own-publications'
			)
		).toHaveValue('true');
		expect(
			screen.getByLabelText(
				'allow-authors-to-publish-their-own-publications'
			)
		).toHaveValue('false');
	});
});

describe('getReviewRulesFormData', () => {
	it('namespaces the review rule parameters', () => {
		expect(
			getReviewRulesFormData('_portlet_', {
				authorApprovalAllowed: 'false',
				authorPublishAllowed: '',
				requiredApprovalsCount: '2',
			})
		).toEqual({
			_portlet_reviewRulesAuthorApprovalAllowed: 'false',
			_portlet_reviewRulesAuthorPublishAllowed: '',
			_portlet_reviewRulesRequiredApprovalsCount: '2',
		});
	});
});
