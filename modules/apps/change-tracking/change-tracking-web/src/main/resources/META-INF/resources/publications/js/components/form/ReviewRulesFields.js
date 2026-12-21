/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import ClayForm, {ClayInput, ClaySelect} from '@clayui/form';
import {sub} from 'frontend-js-web';
import React from 'react';

const BOOLEAN_FIELDS = [
	{
		label: 'allow-authors-to-approve-their-own-publications',
		name: 'authorApprovalAllowed',
	},
	{
		label: 'allow-authors-to-publish-their-own-publications',
		name: 'authorPublishAllowed',
	},
];

const getBooleanLabel = (value) =>
	value ? Liferay.Language.get('yes') : Liferay.Language.get('no');

export default function ReviewRulesFields({
	inherited,
	namespace = '',
	onChange,
	values,
}) {
	const requiredApprovalsCountId = `${namespace}reviewRulesRequiredApprovalsCount`;

	return (
		<>
			<ClayForm.Group>
				<label htmlFor={requiredApprovalsCountId}>
					{Liferay.Language.get('required-approvals-count')}
				</label>

				<ClayInput
					id={requiredApprovalsCountId}
					min="0"
					onChange={(event) =>
						onChange({
							...values,
							requiredApprovalsCount: event.target.value,
						})
					}
					placeholder={sub(
						Liferay.Language.get('inherit-x'),
						inherited.requiredApprovalsCount
					)}
					type="number"
					value={values.requiredApprovalsCount}
				/>

				<ClayForm.FeedbackGroup>
					<ClayForm.Text>
						{Liferay.Language.get(
							'leave-this-field-empty-to-inherit-the-value'
						)}
					</ClayForm.Text>
				</ClayForm.FeedbackGroup>
			</ClayForm.Group>

			{BOOLEAN_FIELDS.map(({label, name}) => {
				const id = `${namespace}reviewRules${name.charAt(0).toUpperCase()}${name.slice(1)}`;

				return (
					<ClayForm.Group key={name}>
						<label htmlFor={id}>{Liferay.Language.get(label)}</label>

						<ClaySelect
							id={id}
							onChange={(event) =>
								onChange({
									...values,
									[name]: event.target.value,
								})
							}
							value={values[name]}
						>
							<ClaySelect.Option
								label={sub(
									Liferay.Language.get('inherit-x'),
									getBooleanLabel(inherited[name])
								)}
								value=""
							/>

							<ClaySelect.Option
								label={Liferay.Language.get('yes')}
								value="true"
							/>

							<ClaySelect.Option
								label={Liferay.Language.get('no')}
								value="false"
							/>
						</ClaySelect>
					</ClayForm.Group>
				);
			})}
		</>
	);
}

export function getReviewRulesFormData(namespace, values) {
	return {
		[`${namespace}reviewRulesAuthorApprovalAllowed`]:
			values.authorApprovalAllowed,
		[`${namespace}reviewRulesAuthorPublishAllowed`]:
			values.authorPublishAllowed,
		[`${namespace}reviewRulesRequiredApprovalsCount`]:
			values.requiredApprovalsCount,
	};
}
