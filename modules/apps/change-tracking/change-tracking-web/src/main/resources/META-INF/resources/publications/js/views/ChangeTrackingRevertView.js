/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import ClayAlert from '@clayui/alert';
import ClayButton from '@clayui/button';
import ClayForm, {
	ClayCheckbox,
	ClayInput,
	ClayRadio,
	ClayRadioGroup,
	ClayToggle,
} from '@clayui/form';
import ClayIcon from '@clayui/icon';
import ClayLabel from '@clayui/label';
import ClayTable from '@clayui/table';
import {fetch, navigate, objectToFormData, sub} from 'frontend-js-web';
import React, {useMemo, useState} from 'react';

const CHANGE_TYPES = {
	0: {displayType: 'success', label: Liferay.Language.get('added')},
	1: {displayType: 'danger', label: Liferay.Language.get('deleted')},
	2: {displayType: 'info', label: Liferay.Language.get('modified')},
};

const compare = (a, b) => a.toLowerCase().localeCompare(b.toLowerCase());

function groupChanges(changes) {
	const sites = {};

	changes.forEach((change) => {
		const types = sites[change.siteName] || {};

		sites[change.siteName] = types;

		const typeChanges = types[change.typeName] || [];

		types[change.typeName] = typeChanges;

		typeChanges.push(change);
	});

	return Object.keys(sites)
		.sort(compare)
		.map((siteName) => ({
			siteName,
			types: Object.keys(sites[siteName])
				.sort(compare)
				.map((typeName) => ({
					changes: sites[siteName][typeName].sort((a, b) =>
						compare(a.title, b.title)
					),
					typeName,
				})),
		}));
}

export default function ChangeTrackingRevertView({
	changes,
	conflicts,
	ctCollectionId,
	defaultName,
	errorMessage,
	namespace,
	redirect,
	revertURL,
}) {
	const [conflictsConfirmed, setConflictsConfirmed] = useState(false);
	const [name, setName] = useState(defaultName);
	const [publishTime, setPublishTime] = useState('now');
	const [showHideable, setShowHideable] = useState(false);
	const [submitErrorMessage, setSubmitErrorMessage] = useState(null);
	const [submitting, setSubmitting] = useState(false);

	const titles = useMemo(
		() =>
			Object.fromEntries(
				changes.map((change) => [change.modelKey, change.title])
			),
		[changes]
	);

	const visibleChanges = changes.filter(
		(change) => showHideable || !change.hideable
	);

	if (errorMessage) {
		return (
			<div className="sheet sheet-lg">
				<ClayAlert
					displayType="danger"
					title={Liferay.Language.get('error')}
				>
					{errorMessage}
				</ClayAlert>

				<ClayButton
					displayType="secondary"
					onClick={() => navigate(redirect)}
				>
					{Liferay.Language.get('back')}
				</ClayButton>
			</div>
		);
	}

	const handleSubmit = (event) => {
		event.preventDefault();

		setSubmitErrorMessage(null);
		setSubmitting(true);

		fetch(revertURL, {
			body: objectToFormData({
				[`${namespace}confirmConflicts`]: conflictsConfirmed,
				[`${namespace}ctCollectionId`]: ctCollectionId,
				[`${namespace}name`]: name,
				[`${namespace}publishTime`]: publishTime,
			}),
			method: 'POST',
		})
			.then((response) => response.json())
			.then((responseJSON) => {
				if (responseJSON.errorMessage) {
					setSubmitErrorMessage(responseJSON.errorMessage);
					setSubmitting(false);

					return;
				}

				navigate(responseJSON.revertedRedirectURL);
			})
			.catch(() => {
				setSubmitErrorMessage(
					Liferay.Language.get('failed-to-revert-publication')
				);
				setSubmitting(false);
			});
	};

	return (
		<div className="sheet sheet-lg">
			<ClayForm onSubmit={handleSubmit}>
				<div className="sheet-header">
					<h2 className="sheet-title">
						{Liferay.Language.get('review-revert')}
					</h2>

					<div className="sheet-text">
						{Liferay.Language.get(
							'the-following-changes-will-be-made-to-production-when-the-revert-is-published'
						)}
					</div>
				</div>

				{submitErrorMessage && (
					<ClayAlert
						displayType="danger"
						title={Liferay.Language.get('error')}
					>
						{submitErrorMessage}
					</ClayAlert>
				)}

				{!!conflicts.length && (
					<ClayAlert
						displayType="warning"
						title={sub(
							Liferay.Language.get(
								'later-publications-changed-x-of-these-items'
							),
							conflicts.length
						)}
					>
						<p>
							{Liferay.Language.get(
								'reverting-overwrites-the-changes-from-later-publications-on-these-items'
							)}
						</p>

						<ul>
							{conflicts.map((conflict, index) => (
								<li key={index}>
									{sub(
										Liferay.Language.get(
											'x-was-changed-by-x-x-ago'
										),
										titles[conflict.modelKey],
										conflict.ctCollectionName,
										conflict.timeDescription
									)}{' '}
									<a href={conflict.viewURL}>
										{Liferay.Language.get('review-changes')}
									</a>
								</li>
							))}
						</ul>

						<ClayCheckbox
							checked={conflictsConfirmed}
							label={Liferay.Language.get(
								'i-understand-that-reverting-overwrites-these-changes'
							)}
							onChange={() =>
								setConflictsConfirmed(!conflictsConfirmed)
							}
						/>
					</ClayAlert>
				)}

				<div className="autofit-row mb-3">
					<div className="autofit-col autofit-col-expand">
						<h3 className="sheet-subtitle">
							{sub(
								Liferay.Language.get('x-items'),
								visibleChanges.length
							)}
						</h3>
					</div>

					<div className="autofit-col">
						<ClayToggle
							label={Liferay.Language.get('show-all-items')}
							onToggle={() => setShowHideable(!showHideable)}
							toggled={showHideable}
						/>
					</div>
				</div>

				{groupChanges(visibleChanges).map((site) => (
					<div className="mb-4" key={site.siteName}>
						<h4>{site.siteName}</h4>

						<ClayTable className="publications-table">
							<ClayTable.Head>
								<ClayTable.Row>
									<ClayTable.Cell
										headingCell
										style={{width: '75%'}}
									>
										{Liferay.Language.get('change[noun]')}
									</ClayTable.Cell>

									<ClayTable.Cell
										headingCell
										style={{width: '25%'}}
									>
										{Liferay.Language.get('type')}
									</ClayTable.Cell>
								</ClayTable.Row>
							</ClayTable.Head>

							<ClayTable.Body>
								{site.types.map((type) => (
									<React.Fragment key={type.typeName}>
										<ClayTable.Row divider>
											<ClayTable.Cell colSpan={2}>
												{type.typeName}
											</ClayTable.Cell>
										</ClayTable.Row>

										{type.changes.map((change) => (
											<ClayTable.Row
												key={change.ctEntryId}
											>
												<ClayTable.Cell>
													{change.title}

													{change.conflict && (
														<ClayIcon
															aria-label={Liferay.Language.get(
																'this-item-was-changed-by-a-later-publication'
															)}
															className="ml-2 text-warning"
															symbol="warning-full"
															title={Liferay.Language.get(
																'this-item-was-changed-by-a-later-publication'
															)}
														/>
													)}
												</ClayTable.Cell>

												<ClayTable.Cell>
													<ClayLabel
														displayType={
															CHANGE_TYPES[
																change
																	.changeType
															].displayType
														}
													>
														{
															CHANGE_TYPES[
																change
																	.changeType
															].label
														}
													</ClayLabel>
												</ClayTable.Cell>
											</ClayTable.Row>
										))}
									</React.Fragment>
								))}
							</ClayTable.Body>
						</ClayTable>
					</div>
				))}

				<ClayForm.Group>
					<label htmlFor={`${namespace}revertName`}>
						{Liferay.Language.get('name')}
					</label>

					<ClayInput
						id={`${namespace}revertName`}
						onChange={(event) => setName(event.target.value)}
						required
						value={name}
					/>
				</ClayForm.Group>

				<fieldset className="publications-fieldset">
					<legend className="fieldset-legend">
						<span className="legend">
							{Liferay.Language.get(
								'when-do-you-want-to-publish'
							)}
						</span>
					</legend>

					<ClayRadioGroup
						onChange={setPublishTime}
						value={publishTime}
					>
						<ClayRadio
							id="publishTimeNow"
							label={Liferay.Language.get(
								'revert-your-changes-to-production-immediately'
							)}
							value="now"
						/>

						<ClayRadio
							id="publishTimeLater"
							label={Liferay.Language.get(
								'create-the-revert-as-a-publication-to-review-before-publishing'
							)}
							value="later"
						/>
					</ClayRadioGroup>
				</fieldset>

				<ClayButton.Group spaced>
					<ClayButton
						disabled={
							submitting ||
							!name ||
							(!!conflicts.length && !conflictsConfirmed)
						}
						displayType="primary"
						type="submit"
					>
						{publishTime === 'now'
							? Liferay.Language.get('revert-and-publish')
							: Liferay.Language.get(
									'revert-and-create-publication'
								)}
					</ClayButton>

					<ClayButton
						displayType="secondary"
						onClick={() => navigate(redirect)}
					>
						{Liferay.Language.get('cancel')}
					</ClayButton>
				</ClayButton.Group>
			</ClayForm>
		</div>
	);
}
