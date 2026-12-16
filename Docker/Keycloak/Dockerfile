FROM quay.io/keycloak/keycloak:26.8.1
COPY --chown=1000:0 realm/railbooking-realm.json /opt/keycloak/realm-template/railbooking-realm.json
COPY --chown=1000:0 entrypoint.sh /opt/keycloak/bin/railbooking-entrypoint.sh
RUN chmod 755 /opt/keycloak/bin/railbooking-entrypoint.sh
ENTRYPOINT ["/opt/keycloak/bin/railbooking-entrypoint.sh"]
