/**
 * SPDX-FileCopyrightText: (c) 2000 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.object.web.internal.change.tracking.spi.display;

import com.liferay.change.tracking.spi.display.BaseCTDisplayRenderer;
import com.liferay.change.tracking.spi.display.CTDisplayRenderer;
import com.liferay.object.model.ObjectDefinition;
import com.liferay.object.model.ObjectEntry;
import com.liferay.object.model.ObjectField;
import com.liferay.object.service.ObjectDefinitionLocalService;
import com.liferay.object.service.ObjectFieldLocalService;
import com.liferay.portal.kernel.exception.PortalException;
import com.liferay.portal.kernel.util.LocaleUtil;

import java.io.Serializable;

import java.util.Locale;
import java.util.Map;

import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

/**
 * @author David Truong
 */
@Component(service = CTDisplayRenderer.class)
public class ObjectEntryCTDisplayRenderer
	extends BaseCTDisplayRenderer<ObjectEntry> {

	@Override
	public Class<ObjectEntry> getModelClass() {
		return ObjectEntry.class;
	}

	@Override
	public String getTitle(Locale locale, ObjectEntry objectEntry)
		throws PortalException {

		return objectEntry.getTitleValue(LocaleUtil.toLanguageId(locale));
	}

	@Override
	protected void buildDisplay(DisplayBuilder<ObjectEntry> displayBuilder)
		throws PortalException {

		Locale locale = displayBuilder.getLocale();
		ObjectEntry objectEntry = displayBuilder.getModel();

		ObjectDefinition objectDefinition =
			_objectDefinitionLocalService.getObjectDefinition(
				objectEntry.getObjectDefinitionId());

		displayBuilder.display(
			"object", objectDefinition.getLabel(locale)
		).display(
			"created-by", objectEntry.getUserName()
		).display(
			"create-date", objectEntry.getCreateDate()
		).display(
			"last-modified", objectEntry.getModifiedDate()
		).display(
			"version", objectEntry.getVersion()
		);

		Map<String, Serializable> values = objectEntry.getValues();

		for (ObjectField objectField :
				_objectFieldLocalService.getObjectFields(
					objectEntry.getObjectDefinitionId())) {

			if (objectField.isSystem()) {
				continue;
			}

			displayBuilder.display(
				objectField.getLabel(locale),
				values.get(objectField.getName()));
		}
	}

	@Reference
	private ObjectDefinitionLocalService _objectDefinitionLocalService;

	@Reference
	private ObjectFieldLocalService _objectFieldLocalService;

}