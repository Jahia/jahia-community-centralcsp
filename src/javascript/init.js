import {registry} from '@jahia/ui-extender';
import i18next from 'i18next';
import register from './CentralCsp/register';

export default function () {
    registry.add('callback', 'jahia-community-centralcsp', {
        targets: ['jahiaApp-init:50'],
        callback: async () => {
            await i18next.loadNamespaces('jahia-community-centralcsp', () => {
                console.debug('%c jahia-community-centralcsp: i18n namespace loaded', 'color: #463CBA');
            });
            register();
            console.debug('%c jahia-community-centralcsp: activation completed', 'color: #463CBA');
        }
    });
}
