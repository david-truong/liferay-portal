/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2025-06
 */

import ClayAlert from '@clayui/alert';
import ClayButton from '@clayui/button';
import ClayForm, {
	ClayCheckbox,
	ClayInput,
	ClayRadio,
	ClaySelectWithOption,
} from '@clayui/form';
import ClayLabel from '@clayui/label';
import {fetch, navigate, objectToFormData, sub} from 'frontend-js-web';
import React, {useMemo, useState} from 'react';

import {
	GROUP_BY_AUTHOR,
	GROUP_BY_CONFLICT,
	GROUP_BY_MANUAL,
	GROUP_BY_SITE,
	GROUP_BY_TYPE,
	getDefaultKeptGroupKey,
	getGroupLabel,
	getGroupSummary,
	groupComponents,
	isSpanning,
	truncate,
} from '../util/splitUtil';

const GROUP_BY_OPTIONS = [
	{label: Liferay.Language.get('site'), value: GROUP_BY_SITE},
	{label: Liferay.Language.get('type'), value: GROUP_BY_TYPE},
	{label: Liferay.Language.get('author'), value: GROUP_BY_AUTHOR},
	{label: Liferay.Language.get('conflict-status'), value: GROUP_BY_CONFLICT},
	{label: Liferay.Language.get('manual'), value: GROUP_BY_MANUAL},
];

function getComponentLabel(component) {
	const label = component.titles.join(', ');

	const hiddenCount = component.ctEntryIds.length - component.titles.length;

	if (hiddenCount > 0) {
		return sub(Liferay.Language.get('x-and-x-more'), label, hiddenCount);
	}

	return label;
}

function GroupingStep({components, groupBy, labels, onChange, onNext}) {
	const groups = useMemo(
		() => groupComponents(components, groupBy),
		[components, groupBy]
	);

	return (
		<>
			<p className="sheet-text">
				{sub(
					Liferay.Language.get(
						'this-publication-contains-x-sets-of-changes-that-can-be-published-independently'
					),
					components.length
				)}
			</p>

			{components.length < 2 ? (
				<ClayAlert displayType="info">
					{Liferay.Language.get(
						'this-publication-cannot-be-split-because-all-of-its-changes-depend-on-each-other'
					)}
				</ClayAlert>
			) : (
				<>
					<ClayForm.Group>
						<label htmlFor="splitGroupBy">
							{Liferay.Language.get('group-changes-by')}
						</label>

						<ClaySelectWithOption
							id="splitGroupBy"
							onChange={(event) => onChange(event.target.value)}
							options={GROUP_BY_OPTIONS}
							value={groupBy}
						/>
					</ClayForm.Group>

					<ul className="list-unstyled">
						{groups.map((group) => (
							<li key={group.key}>
								{sub(
									Liferay.Language.get('x-x-sets-of-changes'),
									getGroupLabel(group.key, groupBy, labels),
									group.componentIds.length
								)}
							</li>
						))}
					</ul>

					<ClayButton displayType="primary" onClick={onNext}>
						{Liferay.Language.get('next')}
					</ClayButton>
				</>
			)}
		</>
	);
}

function GroupSection({
	componentsById,
	ctCollectionName,
	group,
	groupBy,
	groups,
	kept,
	name,
	nameMaxLength,
	namespace,
	onKeep,
	onMove,
	onNameChange,
}) {
	const summary = getGroupSummary(group, componentsById);

	const inputId = `${namespace}groupName_${group.key}`;

	return (
		<div className="border-bottom mb-4 pb-3">
			<h3 className="sheet-subtitle">
				{group.label}

				<span className="ml-2 text-secondary">
					{sub(
						Liferay.Language.get('x-changes'),
						summary.ctEntriesCount
					)}
				</span>

				{summary.hasConflicts && (
					<ClayLabel className="ml-2" displayType="warning">
						{Liferay.Language.get('conflicting-changes')}
					</ClayLabel>
				)}
			</h3>

			<ClayRadio
				checked={kept}
				label={sub(Liferay.Language.get('keep-in-x'), ctCollectionName)}
				name={`${namespace}keptGroup`}
				onChange={() => onKeep(group.key)}
				value={group.key}
			/>

			{!kept && (
				<ClayForm.Group className="mt-2">
					<label htmlFor={inputId}>
						{Liferay.Language.get('new-publication-name')}
					</label>

					<ClayInput
						id={inputId}
						maxLength={nameMaxLength}
						onChange={(event) =>
							onNameChange(group.key, event.target.value)
						}
						value={name}
					/>
				</ClayForm.Group>
			)}

			{!kept && summary.hasConflicts && (
				<ClayAlert displayType="warning">
					{Liferay.Language.get(
						'changes-that-conflict-with-production-cannot-be-moved-to-a-new-publication'
					)}
				</ClayAlert>
			)}

			<ul className="list-unstyled">
				{group.componentIds.map((componentId) => {
					const component = componentsById[componentId];

					return (
						<li
							className="align-items-center d-flex mb-2"
							key={componentId}
						>
							<span className="flex-grow-1">
								{getComponentLabel(component)}

								{isSpanning(component, groupBy) && (
									<ClayLabel
										className="ml-2"
										displayType="info"
									>
										{Liferay.Language.get(
											'kept-together-because-of-dependencies'
										)}
									</ClayLabel>
								)}

								{component.hasConflicts && (
									<ClayLabel
										className="ml-2"
										displayType="warning"
									>
										{Liferay.Language.get(
											'conflicting-change'
										)}
									</ClayLabel>
								)}
							</span>

							<ClaySelectWithOption
								aria-label={sub(
									Liferay.Language.get('move-x-to'),
									getComponentLabel(component)
								)}
								onChange={(event) =>
									onMove(componentId, event.target.value)
								}
								options={groups.map((option) => ({
									label: option.label,
									value: option.key,
								}))}
								sizing="sm"
								value={group.key}
							/>
						</li>
					);
				})}
			</ul>
		</div>
	);
}

export default function ChangeTrackingSplitView({
	components,
	ctCollectionName,
	nameMaxLength,
	namespace,
	redirect,
	siteNames,
	splitURL,
	typeNames,
	userNames,
}) {
	const componentsById = useMemo(
		() =>
			Object.fromEntries(
				components.map((component) => [component.id, component])
			),
		[components]
	);

	const labels = {siteNames, typeNames, userNames};

	const [copyCollaborators, setCopyCollaborators] = useState(true);
	const [errorMessage, setErrorMessage] = useState(null);
	const [groupBy, setGroupBy] = useState(GROUP_BY_SITE);
	const [groups, setGroups] = useState([]);
	const [keptGroupKey, setKeptGroupKey] = useState(null);
	const [names, setNames] = useState({});
	const [step, setStep] = useState('group');
	const [submitting, setSubmitting] = useState(false);

	const getDefaultName = (label) =>
		truncate(`${ctCollectionName} - ${label}`, nameMaxLength);

	const handleAddGroup = () => {
		const key = `new-${groups.length}`;
		const label = sub(Liferay.Language.get('group-x'), groups.length + 1);

		setGroups([...groups, {componentIds: [], key, label}]);
		setNames({...names, [key]: getDefaultName(label)});
	};

	const handleMove = (componentId, groupKey) => {
		setGroups(
			groups.map((group) => {
				const componentIds = group.componentIds.filter(
					(id) => id !== componentId
				);

				if (group.key === groupKey) {
					componentIds.push(componentId);
				}

				return {...group, componentIds};
			})
		);
	};

	const handleNext = () => {
		const nextGroups = groupComponents(components, groupBy).map(
			(group) => ({
				...group,
				label: getGroupLabel(group.key, groupBy, labels),
			})
		);

		setGroups(nextGroups);
		setKeptGroupKey(getDefaultKeptGroupKey(nextGroups, componentsById));
		setNames(
			Object.fromEntries(
				nextGroups.map((group) => [
					group.key,
					getDefaultName(group.label),
				])
			)
		);
		setStep('review');
	};

	const movedGroups = groups.filter(
		(group) => group.key !== keptGroupKey && group.componentIds.length
	);

	const hasMovedConflicts = movedGroups.some(
		(group) => getGroupSummary(group, componentsById).hasConflicts
	);

	const hasBlankNames = movedGroups.some(
		(group) => !names[group.key]?.trim()
	);

	const handleSubmit = () => {
		setErrorMessage(null);
		setSubmitting(true);

		fetch(splitURL, {
			body: objectToFormData({
				[`${namespace}copyCollaborators`]: copyCollaborators,
				[`${namespace}groups`]: JSON.stringify(
					movedGroups.map((group) => ({
						ctEntryIds: group.componentIds.flatMap(
							(componentId) =>
								componentsById[componentId].ctEntryIds
						),
						name: names[group.key].trim(),
					}))
				),
			}),
			method: 'POST',
		})
			.then((response) => response.json())
			.then((json) => {
				if (json.redirectURL) {
					navigate(json.redirectURL);

					return;
				}

				setErrorMessage(json.errorMessage);
				setSubmitting(false);
			})
			.catch(() => {
				setErrorMessage(
					Liferay.Language.get('an-unexpected-error-occurred')
				);
				setSubmitting(false);
			});
	};

	return (
		<div className="sheet">
			<h2 className="sheet-title">
				{sub(Liferay.Language.get('split-x'), ctCollectionName)}
			</h2>

			<p className="sheet-text">
				{Liferay.Language.get('split-publication-help')}
			</p>

			{errorMessage && (
				<ClayAlert displayType="danger">{errorMessage}</ClayAlert>
			)}

			{step === 'group' ? (
				<GroupingStep
					components={components}
					groupBy={groupBy}
					labels={labels}
					onChange={setGroupBy}
					onNext={handleNext}
				/>
			) : (
				<>
					{groups.map((group) => (
						<GroupSection
							componentsById={componentsById}
							ctCollectionName={ctCollectionName}
							group={group}
							groupBy={groupBy}
							groups={groups}
							key={group.key}
							kept={group.key === keptGroupKey}
							name={names[group.key]}
							nameMaxLength={nameMaxLength}
							namespace={namespace}
							onKeep={setKeptGroupKey}
							onMove={handleMove}
							onNameChange={(key, value) =>
								setNames({...names, [key]: value})
							}
						/>
					))}

					<ClayButton
						className="mb-3"
						displayType="secondary"
						onClick={handleAddGroup}
						small
					>
						{Liferay.Language.get('add-group')}
					</ClayButton>

					<ClayCheckbox
						checked={copyCollaborators}
						label={Liferay.Language.get(
							'copy-collaborators-to-the-new-publications'
						)}
						onChange={() =>
							setCopyCollaborators(!copyCollaborators)
						}
					/>

					{hasMovedConflicts && (
						<ClayAlert displayType="warning">
							{Liferay.Language.get(
								'keep-the-group-with-conflicts-in-this-publication-or-move-its-conflicting-changes-to-the-kept-group'
							)}
						</ClayAlert>
					)}

					<div className="sheet-footer">
						<ClayButton.Group spaced>
							<ClayButton
								disabled={
									submitting ||
									hasBlankNames ||
									hasMovedConflicts ||
									!movedGroups.length
								}
								displayType="primary"
								onClick={handleSubmit}
							>
								{Liferay.Language.get('split')}
							</ClayButton>

							<ClayButton
								disabled={submitting}
								displayType="secondary"
								onClick={() => setStep('group')}
							>
								{Liferay.Language.get('back')}
							</ClayButton>

							<ClayButton
								displayType="unstyled"
								onClick={() => navigate(redirect)}
							>
								{Liferay.Language.get('cancel')}
							</ClayButton>
						</ClayButton.Group>
					</div>
				</>
			)}
		</div>
	);
}
