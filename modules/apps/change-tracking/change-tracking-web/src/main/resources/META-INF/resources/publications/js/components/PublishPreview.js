/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import ClayAlert from '@clayui/alert';
import ClayButton from '@clayui/button';
import ClayLabel from '@clayui/label';
import ClayLink from '@clayui/link';
import ClayLoadingIndicator from '@clayui/loading-indicator';
import ClayPanel from '@clayui/panel';
import ClayTable from '@clayui/table';
import {fetch} from 'frontend-js-web';
import React, {useState} from 'react';

export default function PublishPreview({publishPreviewURL, spritemap}) {
	const [error, setError] = useState(false);
	const [loading, setLoading] = useState(false);
	const [publishPreview, setPublishPreview] = useState(null);

	const loadPublishPreview = () => {
		setError(false);
		setLoading(true);

		fetch(publishPreviewURL)
			.then((response) => {
				if (!response.ok) {
					throw new Error(response.statusText);
				}

				return response.json();
			})
			.then((json) => {
				setLoading(false);
				setPublishPreview(json);
			})
			.catch(() => {
				setError(true);
				setLoading(false);
			});
	};

	return (
		<ClayPanel
			collapsable
			defaultExpanded
			displayTitle={Liferay.Language.get('publish-preview')}
			displayType="secondary"
			showCollapseIcon
			spritemap={spritemap}
		>
			<ClayPanel.Body>
				<p className="text-secondary">
					{Liferay.Language.get('publish-preview-description')}
				</p>

				{error && (
					<ClayAlert
						displayType="danger"
						spritemap={spritemap}
						title={Liferay.Language.get(
							'an-unexpected-error-occurred'
						)}
					/>
				)}

				{loading ? (
					<ClayLoadingIndicator
						aria-label={Liferay.Language.get('loading')}
					/>
				) : (
					<ClayButton
						displayType="secondary"
						onClick={loadPublishPreview}
						small
					>
						{Liferay.Language.get('preview-publish')}
					</ClayButton>
				)}

				{publishPreview && !loading && (
					<PublishPreviewReport
						publishPreview={publishPreview}
						spritemap={spritemap}
					/>
				)}
			</ClayPanel.Body>
		</ClayPanel>
	);
}

function ChangeCountsTable({changeCounts}) {
	if (!changeCounts.length) {
		return <p>{Liferay.Language.get('no-changes-were-found')}</p>;
	}

	const totals = changeCounts.reduce(
		(totals, changeCount) => ({
			additionCount: totals.additionCount + changeCount.additionCount,
			deletionCount: totals.deletionCount + changeCount.deletionCount,
			modificationCount:
				totals.modificationCount + changeCount.modificationCount,
		}),
		{additionCount: 0, deletionCount: 0, modificationCount: 0}
	);

	return (
		<ClayTable>
			<ClayTable.Head>
				<ClayTable.Row>
					<ClayTable.Cell headingCell>
						{Liferay.Language.get('site')}
					</ClayTable.Cell>

					<ClayTable.Cell headingCell>
						{Liferay.Language.get('type')}
					</ClayTable.Cell>

					<ClayTable.Cell headingCell>
						{Liferay.Language.get('added')}
					</ClayTable.Cell>

					<ClayTable.Cell headingCell>
						{Liferay.Language.get('modified')}
					</ClayTable.Cell>

					<ClayTable.Cell headingCell>
						{Liferay.Language.get('deleted')}
					</ClayTable.Cell>
				</ClayTable.Row>
			</ClayTable.Head>

			<ClayTable.Body>
				{changeCounts.map((changeCount, index) => (
					<ClayTable.Row key={index}>
						<ClayTable.Cell>{changeCount.siteName}</ClayTable.Cell>

						<ClayTable.Cell>
							<ClayLink href={changeCount.href}>
								{changeCount.typeName}
							</ClayLink>
						</ClayTable.Cell>

						<ClayTable.Cell>
							{changeCount.additionCount}
						</ClayTable.Cell>

						<ClayTable.Cell>
							{changeCount.modificationCount}
						</ClayTable.Cell>

						<ClayTable.Cell>
							{changeCount.deletionCount}
						</ClayTable.Cell>
					</ClayTable.Row>
				))}

				<ClayTable.Row>
					<ClayTable.Cell colSpan={2}>
						<strong>{Liferay.Language.get('total')}</strong>
					</ClayTable.Cell>

					<ClayTable.Cell>
						<strong>{totals.additionCount}</strong>
					</ClayTable.Cell>

					<ClayTable.Cell>
						<strong>{totals.modificationCount}</strong>
					</ClayTable.Cell>

					<ClayTable.Cell>
						<strong>{totals.deletionCount}</strong>
					</ClayTable.Cell>
				</ClayTable.Row>
			</ClayTable.Body>
		</ClayTable>
	);
}

function ConflictsList({conflicts, spritemap}) {
	if (!conflicts.length) {
		return <p>{Liferay.Language.get('no-conflicts-were-found')}</p>;
	}

	return conflicts.map((conflict, index) => (
		<ClayAlert
			displayType={conflict.resolved ? 'success' : 'warning'}
			key={index}
			spritemap={spritemap}
			title={`${conflict.title} (${conflict.typeName})`}
		>
			<strong>{`${conflict.conflictDescription}: `}</strong>

			{conflict.resolutionDescription}
		</ClayAlert>
	));
}

function FriendlyURLChangesTable({friendlyURLChanges, spritemap}) {
	if (!friendlyURLChanges.length) {
		return <p>{Liferay.Language.get('no-friendly-urls-will-change')}</p>;
	}

	return (
		<ClayTable>
			<ClayTable.Head>
				<ClayTable.Row>
					<ClayTable.Cell headingCell>
						{Liferay.Language.get('page')}
					</ClayTable.Cell>

					<ClayTable.Cell headingCell>
						{Liferay.Language.get('site')}
					</ClayTable.Cell>

					<ClayTable.Cell headingCell>
						{Liferay.Language.get('language')}
					</ClayTable.Cell>

					<ClayTable.Cell headingCell>
						{Liferay.Language.get('current-friendly-url')}
					</ClayTable.Cell>

					<ClayTable.Cell headingCell>
						{Liferay.Language.get('new-friendly-url')}
					</ClayTable.Cell>
				</ClayTable.Row>
			</ClayTable.Head>

			<ClayTable.Body>
				{friendlyURLChanges.map((friendlyURLChange, index) => (
					<ClayTable.Row key={index}>
						<ClayTable.Cell>
							{friendlyURLChange.pageName}
						</ClayTable.Cell>

						<ClayTable.Cell>
							{friendlyURLChange.siteName}
						</ClayTable.Cell>

						<ClayTable.Cell>
							{friendlyURLChange.language}
						</ClayTable.Cell>

						<ClayTable.Cell>
							{friendlyURLChange.productionFriendlyURL ||
								Liferay.Language.get('none')}
						</ClayTable.Cell>

						<ClayTable.Cell>
							{friendlyURLChange.publicationFriendlyURL ||
								Liferay.Language.get('none')}

							{friendlyURLChange.automaticallyResolved && (
								<ClayLabel
									className="ml-2"
									displayType="info"
									spritemap={spritemap}
								>
									{Liferay.Language.get(
										'automatically-resolved'
									)}
								</ClayLabel>
							)}
						</ClayTable.Cell>
					</ClayTable.Row>
				))}
			</ClayTable.Body>
		</ClayTable>
	);
}

function NameList({names}) {
	if (!names.length) {
		return <p>{Liferay.Language.get('none')}</p>;
	}

	return (
		<ul>
			{names.map((name) => (
				<li key={name}>{name}</li>
			))}
		</ul>
	);
}

function PublishPreviewReport({publishPreview, spritemap}) {
	const {
		changeCounts,
		conflicts,
		friendlyURLChanges,
		latestCTSchemaVersion,
		pages,
	} = publishPreview;

	const resolvedConflicts = conflicts.filter((conflict) => conflict.resolved);
	const unresolvedConflicts = conflicts.filter(
		(conflict) => !conflict.resolved
	);

	return (
		<div className="mt-3">
			<h3 className="sheet-subtitle">
				{Liferay.Language.get('schema-version')}
			</h3>

			<ClayLabel
				displayType={latestCTSchemaVersion ? 'success' : 'danger'}
				spritemap={spritemap}
			>
				{latestCTSchemaVersion
					? Liferay.Language.get('up-to-date')
					: Liferay.Language.get('out-of-date')}
			</ClayLabel>

			<h3 className="mt-4 sheet-subtitle">
				{Liferay.Language.get('changes')}
			</h3>

			<ChangeCountsTable changeCounts={changeCounts} />

			<h3 className="mt-4 sheet-subtitle">
				{Liferay.Language.get('affected-sites')}
			</h3>

			<NameList
				names={[
					...new Set(
						changeCounts.map((changeCount) => changeCount.siteName)
					),
				]}
			/>

			<h3 className="mt-4 sheet-subtitle">
				{Liferay.Language.get('affected-pages')}
			</h3>

			<NameList
				names={pages.map((page) => `${page.name} (${page.siteName})`)}
			/>

			<h3 className="mt-4 sheet-subtitle">
				{Liferay.Language.get('friendly-url-changes')}
			</h3>

			<FriendlyURLChangesTable
				friendlyURLChanges={friendlyURLChanges}
				spritemap={spritemap}
			/>

			<h3 className="mt-4 sheet-subtitle">
				{`${Liferay.Language.get('needs-manual-resolution')} (${
					unresolvedConflicts.length
				})`}
			</h3>

			<ConflictsList
				conflicts={unresolvedConflicts}
				spritemap={spritemap}
			/>

			<h3 className="mt-4 sheet-subtitle">
				{`${Liferay.Language.get('automatically-resolved')} (${
					resolvedConflicts.length
				})`}
			</h3>

			<ConflictsList
				conflicts={resolvedConflicts}
				spritemap={spritemap}
			/>
		</div>
	);
}
