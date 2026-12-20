/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2025-06
 */

import {expect, mergeTests} from '@playwright/test';
import {createReadStream} from 'fs';
import path from 'path';

import {changeTrackingPagesTest} from '../../../fixtures/changeTrackingPagesTest';
import {dataApiHelpersTest} from '../../../fixtures/dataApiHelpersTest';
import {featureFlagsTest} from '../../../fixtures/featureFlagsTest';
import getRandomString from '../../../utils/getRandomString';
import getBasicWebContentStructureId from '../../../utils/structured-content/getBasicWebContentStructureId';

export const test = mergeTests(
	dataApiHelpersTest,
	changeTrackingPagesTest,
	featureFlagsTest({
		'LPD-20183': {enabled: true},
	})
);

let file;
let journalArticleTitle;

test.beforeEach(async ({apiHelpers, ctCollection}) => {
	const site =
		await apiHelpers.headlessAdminUser.getSiteByFriendlyUrlPath('guest');

	await apiHelpers.headlessChangeTracking.checkoutCTCollection(
		ctCollection.body.id
	);

	file = await apiHelpers.headlessDelivery.postDocument(
		site.id,
		createReadStream(path.join(__dirname, '/dependencies/attachment.txt'))
	);

	journalArticleTitle = getRandomString();

	await apiHelpers.jsonWebServicesJournal.addWebContent({
		ddmStructureId: await getBasicWebContentStructureId(apiHelpers),
		groupId: site.id,
		titleMap: {en_US: journalArticleTitle},
	});

	await apiHelpers.headlessChangeTracking.checkoutCTCollection(0);
});

test('Can split a publication into smaller publications', async ({
	apiHelpers,
	changeTrackingPage,
	ctCollection,
	page,
}) => {
	await changeTrackingPage.goToReviewChanges(ctCollection.body.name);

	await page.locator('.publications-tbar .dropdown').click();

	await page.getByRole('menuitem', {name: 'Split Publication'}).click();

	await page.getByLabel('Group Changes By').selectOption('type');

	await page.getByRole('button', {name: 'Next'}).click();

	await page.getByRole('radio').first().check();

	const name = getRandomString();

	await page.getByLabel('New Publication Name').fill(name);

	await page.getByRole('button', {exact: true, name: 'Split'}).click();

	await expect(page.getByText(name)).toBeVisible();

	const reviewLink = page.getByRole('link', {name: 'Review Changes'});

	await expect(reviewLink).toBeVisible();

	const ctCollectionId = new URL(
		await reviewLink.getAttribute('href'),
		page.url()
	).searchParams.get(
		'_com_liferay_change_tracking_web_portlet_PublicationsPortlet_ctCollectionId'
	);

	try {
		await reviewLink.click();

		await expect(
			changeTrackingPage.frontendDataSetEntries.getByText(
				journalArticleTitle
			)
		).toBeVisible();

		await expect(
			changeTrackingPage.frontendDataSetEntries.getByText(file.title)
		).toBeHidden();

		await changeTrackingPage.goToReviewChanges(ctCollection.body.name);

		await expect(
			changeTrackingPage.frontendDataSetEntries.getByText(file.title)
		).toBeVisible();

		await expect(
			changeTrackingPage.frontendDataSetEntries.getByText(
				journalArticleTitle
			)
		).toBeHidden();
	}
	finally {
		await apiHelpers.headlessChangeTracking.deleteCTCollection(
			Number(ctCollectionId)
		);
	}
});
