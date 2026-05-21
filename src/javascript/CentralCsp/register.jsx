import React from 'react';
import {registry} from '@jahia/ui-extender';
import CentralCspRoute from './CentralCspRoute';

export default function register() {
    registry.add('adminRoute', 'jahia-community-centralcsp', {
        icon: window.jahia.moonstone.toIconComponent('Shield'),
        targets: ['administration-sites:999'],
        requiredPermission: 'siteAdminCentralCsp',
        label: 'jahia-community-centralcsp:label.menuEntry',
        isSelectable: true,
        render: () => React.createElement(CentralCspRoute)
    });
}
