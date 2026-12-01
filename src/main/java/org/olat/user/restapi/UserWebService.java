/**
 * <a href="http://www.openolat.org">
 * OpenOLAT - Online Learning and Training</a><br>
 * <p>
 * Licensed under the Apache License, Version 2.0 (the "License"); <br>
 * you may not use this file except in compliance with the License.<br>
 * You may obtain a copy of the License at the
 * <a href="http://www.apache.org/licenses/LICENSE-2.0">Apache homepage</a>
 * <p>
 * Unless required by applicable law or agreed to in writing,<br>
 * software distributed under the License is distributed on an "AS IS" BASIS, <br>
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. <br>
 * See the License for the specific language governing permissions and <br>
 * limitations under the License.
 * <p>
 * Initial code contributed and copyrighted by<br>
 * frentix GmbH, http://www.frentix.com
 * <p>
 */
package org.olat.user.restapi;

import static org.olat.restapi.security.RestSecurityHelper.getIdentity;
import static org.olat.restapi.security.RestSecurityHelper.getLocale;
import static org.olat.restapi.security.RestSecurityHelper.getRoles;
import static org.olat.restapi.security.RestSecurityHelper.getUserRequest;
import static org.olat.restapi.security.RestSecurityHelper.itself;
import static org.olat.user.restapi.UserVOFactory.formatDbUserProperty;
import static org.olat.user.restapi.UserVOFactory.get;
import static org.olat.user.restapi.UserVOFactory.getManaged;
import static org.olat.user.restapi.UserVOFactory.parseUserProperty;
import static org.olat.user.restapi.UserVOFactory.post;

import java.io.File;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.HEAD;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.CacheControl;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.MultivaluedMap;
import jakarta.ws.rs.core.Request;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.Response.Status;
import jakarta.ws.rs.core.UriInfo;

import org.apache.logging.log4j.Logger;
import org.olat.admin.user.UserSearchForm;
import org.olat.basesecurity.Authentication;
import org.olat.basesecurity.BaseSecurity;
import org.olat.basesecurity.BaseSecurityModule;
import org.olat.basesecurity.IdentityPowerSearchQueries;
import org.olat.basesecurity.OrganisationRoles;
import org.olat.basesecurity.OrganisationService;
import org.olat.basesecurity.SearchIdentityParams;
import org.olat.basesecurity.SearchIdentityParams.AuthProviders;
import org.olat.basesecurity.model.IdentityRefImpl;
import org.olat.core.CoreSpringFactory;
import org.olat.core.commons.persistence.DB;
import org.olat.core.gui.components.form.ValidationError;
import org.olat.core.gui.translator.PackageTranslator;
import org.olat.core.gui.translator.Translator;
import org.olat.core.id.Identity;
import org.olat.core.id.Organisation;
import org.olat.core.id.Preferences;
import org.olat.core.id.Roles;
import org.olat.core.id.RolesByOrganisation;
import org.olat.core.id.User;
import org.olat.core.id.UserConstants;
import org.olat.core.logging.Tracing;
import org.olat.core.util.StringHelper;
import org.olat.core.util.Util;
import org.olat.core.util.vfs.LocalFileImpl;
import org.olat.core.util.vfs.VFSLeaf;
import org.olat.login.auth.AuthenticationProviderSPI;
import org.olat.restapi.group.MyGroupWebService;
import org.olat.restapi.support.MultipartReader;
import org.olat.restapi.support.ObjectFactory;
import org.olat.restapi.support.vo.ErrorVO;
import org.olat.user.PortraitSize;
import org.olat.user.UserLifecycleManager;
import org.olat.user.UserManager;
import org.olat.user.UserPortraitService;
import org.olat.user.propertyhandlers.UserPropertyHandler;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * This web service handles functionalities related to <code>User</code>.
 * 
 * @author srosse, stephane.rosse@frentix.com
 */

@Tag (name = "Users")
@Path("users")
@Component
public class UserWebService {
	
	private static final Logger log = Tracing.createLoggerFor(UserWebService.class);
	
	private static final String VERSION = "1.0";
	
	public static final String PROPERTY_HANDLER_IDENTIFIER = UserWebService.class.getName();
	
	public static final CacheControl cc = new CacheControl();
	static {
		cc.setMaxAge(-1);
	}
	
	@Autowired
	private DB dbInstance;
	@Autowired
	private UserManager userManager;
	@Autowired
	private BaseSecurity securityManager;
	@Autowired
	private BaseSecurityModule securityModule;
	@Autowired
	private UserPortraitService userPortraitService;
	@Autowired
	private OrganisationService organisationService;
	@Autowired
	private UserLifecycleManager userLifecycleManager;
	@Autowired
	private IdentityPowerSearchQueries identitySearchQueries;
	
	/**
	 * The version of the User Web Service
	 * 
	 * @return The version number
	 */
	@GET
	@Path("version")
	@Operation(summary = "The version of the User Web Service", description = "The version of the User Web Service")
	@ApiResponse(responseCode = "200", description = "The version of this specific Web Service")
	@Produces(MediaType.TEXT_PLAIN)
	public Response getVersion() {
		return Response.ok(VERSION).build();
	}
	
	/**
	 * Search users and return them in a simple form (without user properties). User properties
	 * can be added two the query parameters. If the authUsername and the authProvider are set,
	 * the search is made only with these two parameters because they are sufficient to return
	 * a single user.<br>
	 * The search with login and user properties are made default with wild cards. If an exact
	 * match is needed, the parameter msut be quoted:<br>
	 * users?login="username"<br>
	 * Don't forget the right escaping in the URL!<br>
	 * You can make a search with the user properties like this:<br>
	 * users?telMobile=39847592&login=test
	 * <br >/ The lookup is possible for authors, usermanagers and system administrators. Normal
	 * users are not allowed to use the lookup service.
	 * 
	 * @param login The login (search with like)
	 * @param authProvider An authentication provider (optional)
	 * @param authUsername An specific username from the authentication provider
	 * @param modifiedSince Only users modified after or at this date (ISO 8601)
	 * @param uriInfo The URI infos
	 * @param httpRequest The HTTP request
	 * @return An array of users
	 */
	@GET
	@Operation(summary = "Search users and return them in a simple form ", description = "Search users and return them in a simple form (without user properties). User properties\n" + 
			" can be added two the query parameters. If the authUsername and the authProvider are set,\n" + 
			" the search is made only with these two parameters because they are sufficient to return\n" + 
			" a single user.<br>\n" + 
			" The search with login and user properties are made default with wild cards. If an exact\n" + 
			" match is needed, the parameter msut be quoted:<br>\n" + 
			" users?login=\"username\"<br>\n" + 
			" Don't forget the right escaping in the URL!<br>\n" + 
			" You can make a search with the user properties like this:<br>\n" + 
			" users?telMobile=39847592&login=test\n" + 
			" <br> The lookup is possible for authors, usermanagers and system administrators. Normal\n" + 
			" users are not allowed to use the lookup service.<br>\n" + 
			" With the parameter modifiedSince, only the users with a changed user property or status\n" + 
			" since this date are returned, with all their properties, ordered by key.<br>\n" +
			" The endpoint returns per default only the active users. You can send statusVisibleLimit=all\n" +
			" to retrieve all the users.")
	@ApiResponse(responseCode = "200", description = "The list of all users in the OLAT system", content = {
			@Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = UserVO.class))),
			@Content(mediaType = "application/xml", array = @ArraySchema(schema = @Schema(implementation = UserVO.class))) })
	@ApiResponse(responseCode = "400", description = "The modifiedSince date cannot be parsed")
	@ApiResponse(responseCode = "403", description = "The roles of the authenticated user are not sufficient")
	@Produces({MediaType.APPLICATION_XML, MediaType.APPLICATION_JSON})
	public Response getUserListQuery(@QueryParam("login") String login, @QueryParam("externalId") String externalId,
			@QueryParam("authProvider") String authProvider, @QueryParam("authUsername") String authUsername,
			@QueryParam("statusVisibleLimit") @Parameter(description = "Returns per default only the active users. Use statusVisibleLimit=all to retrieve all the users.") String statusVisibleLimit,
			@QueryParam("status") Integer status,
			@QueryParam("modifiedSince") @Parameter(description = "Return only the users changed since this date, ISO 8601 with offset (2026-11-12T04:50:00Z) or as local server time (2026-11-12T05:50:00)") String modifiedSince,
			@Context UriInfo uriInfo, @Context HttpServletRequest httpRequest) {

		// User lookup allowed for authors, usermanagers and admins. For
		// usernamanger and up are considered "administrative" when it comes to
		// lookup of the user properties
		Roles roles = getRoles(httpRequest);
		if(!roles.isAdministrator() && !roles.isUserManager() && !roles.isRolesManager() && !roles.isAuthor()) {
			return Response.serverError().status(Status.FORBIDDEN).build();
		}

		Date modifiedSinceDate = null;
		if(StringHelper.containsNonWhitespace(modifiedSince)) {
			modifiedSinceDate = parseModifiedSince(modifiedSince);
			if(modifiedSinceDate == null) {
				return Response.serverError().status(Status.BAD_REQUEST).build();
			}
		}

		boolean allProperties = StringHelper.containsNonWhitespace(externalId) || StringHelper.containsNonWhitespace(login)
				|| modifiedSinceDate != null;
		boolean isAdministrativeUser = securityModule.isUserAllowedAdminProps(roles);
		MultivaluedMap<String,String> params = uriInfo.getQueryParameters();
		List<Identity> identities;
		//make only a search by authUsername
		if(StringHelper.containsNonWhitespace(authProvider) && StringHelper.containsNonWhitespace(authUsername)) {
			Authentication auth = securityManager.findAuthenticationByAuthusername(authUsername, authProvider, BaseSecurity.DEFAULT_ISSUER);
			if(auth == null) {
				identities = Collections.emptyList();
			} else {
				identities = List.of(auth.getIdentity());
			}
			allProperties |= true;
		} else {
			AuthProviders authProviders = null;
			if(StringHelper.containsNonWhitespace(authProvider)) {
				authProviders = AuthProviders.valueOfPovider(authProvider);
			}
			
			//retrieve and convert the parameters value
			Map<String,String> userProps = new HashMap<>();
			if(!params.isEmpty()) {
				Locale locale = getLocale(httpRequest);
				List<UserPropertyHandler> propertyHandlers = userManager
						.getUserPropertyHandlersFor(PROPERTY_HANDLER_IDENTIFIER, isAdministrativeUser);
				for(UserPropertyHandler handler:propertyHandlers) {
					if(!params.containsKey(handler.getName())) continue;
					
					if(UserConstants.EMAIL.equals(handler.getName())
							|| UserConstants.INSTITUTIONALEMAIL.equals(handler.getName())
							|| UserConstants.NICKNAME.equals(handler.getName())) {
						allProperties |= true;
					}
					
					List<String> values = params.get(handler.getName());
					if(!values.isEmpty()) {
						String value = formatDbUserProperty(values.get(0), handler, locale);
						userProps.put(handler.getName(), value);
					}
				}
			}
			
			Integer validStatus;
			if(isAdministrativeUser && "all".equalsIgnoreCase(statusVisibleLimit)) {
				validStatus = null;
			} else if(status != null && (status < Identity.STATUS_VISIBLE_LIMIT || (status < Identity.STATUS_DELETED && isAdministrativeUser))) {
				validStatus = status;
			} else {
				validStatus = Identity.STATUS_VISIBLE_LIMIT;
			}
			
			SearchIdentityParams searchParams = new SearchIdentityParams(login, userProps, true,
					null, null, authProviders, null, null, null, null, validStatus);
			if(StringHelper.containsNonWhitespace(externalId)) {
				searchParams.setExternalId(externalId);
			}
			searchParams.setModifiedSince(modifiedSinceDate);
			identities = securityManager.getIdentitiesByPowerSearch(searchParams, 0, -1);
		}
		
		
		int count = 0;
		UserVO[] userVOs = new UserVO[identities.size()];
		for(Identity identity:identities) {
			userVOs[count++] = get(identity, allProperties, isAdministrativeUser);
		}
		return Response.ok(userVOs).build();
	}
	
	/**
	 * Parse a date in ISO 8601 with an offset or a zone (2026-11-12T04:50:00Z),
	 * or the standard REST format without offset (local time of the server).
	 * 
	 * @param date The date to parse
	 * @return The date or null if the string cannot be parsed
	 */
	private Date parseModifiedSince(String date) {
		try {
			return Date.from(OffsetDateTime.parse(date.trim()).toInstant());
		} catch (DateTimeParseException e) {
			log.debug("Not an ISO 8601 date with offset: {}", date);
		}
		return ObjectFactory.parseDate(date.trim());
	}
	
	@GET
	@Path("managed")
	@Operation(summary = "Get managed Users", description = "Get managed Users")
	@ApiResponse(responseCode = "200", description = "List of all managed users", content = {
			@Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = ManagedUserVO.class))),
			@Content(mediaType = "application/xml", array = @ArraySchema(schema = @Schema(implementation = ManagedUserVO.class))) })
	@ApiResponse(responseCode = "403", description = "The roles of the authenticated user are not sufficient")
	@Produces({MediaType.APPLICATION_XML, MediaType.APPLICATION_JSON})
	public Response getManagedUsers(@Context HttpServletRequest httpRequest) {
		if(!isUserManager(httpRequest)) {
			return Response.serverError().status(Status.FORBIDDEN).build();
		}
		
		SearchIdentityParams params = new SearchIdentityParams();
		params.setManaged(Boolean.TRUE);
		List<Identity> identities = identitySearchQueries.getIdentitiesByPowerSearch(params, 0, -1);
		int count = 0;
		ManagedUserVO[] userVOs = new ManagedUserVO[identities.size()];
		for(Identity identity:identities) {
			userVOs[count++] = getManaged(identity);
		}
		return Response.ok(userVOs).build();
	}
	
	@GET
	@Path("me")
	@Operation(summary = "Informations of the logged in user", description = "Get the user informations of the currenntly log in user")
	@ApiResponse(responseCode = "200", description = "Informations of the logged in user", content = {
			@Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = UserVO.class))),
			@Content(mediaType = "application/xml", array = @ArraySchema(schema = @Schema(implementation = UserVO.class))) })
	@ApiResponse(responseCode = "403", description = "The roles of the authenticated user are not sufficient")
	@Produces({MediaType.APPLICATION_XML, MediaType.APPLICATION_JSON})
	public Response getMe(@Context HttpServletRequest httpRequest) {
		Identity identity = getIdentity(httpRequest);
		if(identity == null) {
			return Response.serverError().status(Status.FORBIDDEN).build();
		}
		return Response.ok(get(identity, true, false)).build();
	}
	
	/**
	 * Creates and persists a new user entity
	 * 
	 * @param user The user to persist
	 * @param request The HTTP request
	 * @return the new persisted <code>User</code>
	 */
	@PUT
	@Operation(summary = "Creates and persists a new user entity", description = "Creates and persists a new user entity")
	@ApiResponse(responseCode = "200", description = "The persisted user", content = {
			@Content(mediaType = "application/json", schema = @Schema(implementation = UserVO.class)),
			@Content(mediaType = "application/xml", schema = @Schema(implementation = UserVO.class)) })
	@ApiResponse(responseCode = "403", description = "The roles of the authenticated user are not sufficient")
	@ApiResponse(responseCode = "406", description = "The list of errors", content = {
			@Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = ErrorVO.class))),
			@Content(mediaType = "application/xml", array = @ArraySchema(schema = @Schema(implementation = ErrorVO.class))) })
	@Consumes({MediaType.APPLICATION_XML, MediaType.APPLICATION_JSON})
	@Produces({MediaType.APPLICATION_XML, MediaType.APPLICATION_JSON})
	public Response create(UserVO user, @Context HttpServletRequest request) {
		if(!isUserManager(request)) {
			return Response.serverError().status(Status.FORBIDDEN).build();
		}
		
		if (!syntaxCheckOlatLogin(user)) {
			Locale locale = getLocale(request);
			Translator translator = Util.createPackageTranslator(UserSearchForm.class, locale);
			String translation = translator.translate("new.error.loginname.empty");
			ErrorVO[] errorVos = new ErrorVO[]{
				new ErrorVO("org.olat.admin.user", "new.error.loginname.empty", translation)
			};
			return Response.ok(errorVos).status(Status.NOT_ACCEPTABLE).build();
		}
			
		// Check if login and nickname are still available (DB constraints on both)
		Identity identityLogin = securityManager.findIdentityByLogin(user.getLogin());
		Identity identityNickname = securityManager.findIdentityByNickName(user.getLogin());
		if (identityLogin != null || identityNickname != null) {
			Locale locale = getLocale(request);
			Translator translator = Util.createPackageTranslator(UserSearchForm.class, locale);
			String translation = translator.translate("new.error.loginname.choosen");
			ErrorVO[] errorVos = new ErrorVO[]{
				new ErrorVO("org.olat.admin.user", "new.error.loginname.choosen", translation)
			};
			return Response.ok(errorVos).status(Status.NOT_ACCEPTABLE).build();
		}
		
		List<ErrorVO> errors = validateUser(null, user, request);
		if(errors.isEmpty()) {
			User newUser = userManager.createUser(user.getFirstName(), user.getLastName(), user.getEmail());
			
			String identityName = securityModule.isIdentityNameAutoGenerated() ? null : user.getLogin();
			String provider = StringHelper.containsNonWhitespace(user.getPassword()) ? BaseSecurityModule.getDefaultAuthProviderIdentifier() : null;
			Identity doer = getIdentity(request);
			Identity id = securityManager
					.createAndPersistIdentityAndUserWithOrganisation(identityName, user.getLogin(), user.getExternalId(), newUser,
							provider, BaseSecurity.DEFAULT_ISSUER, null, user.getLogin(), user.getPassword(), null, null, doer);
			post(newUser, user, getLocale(request));// Can always save e-mail of new user
			userManager.updateUser(id, newUser);
			return Response.ok(get(id)).build();
		}
		
		//content not ok
		ErrorVO[] errorVos = new ErrorVO[errors.size()];
		errors.toArray(errorVos);
		return Response.ok(errorVos).status(Status.NOT_ACCEPTABLE).build();
	}
	
	/**
	 * This a minimal syntax check specific to the REST API.
	 * 
	 * @param user
	 * @return
	 */
	private boolean syntaxCheckOlatLogin(UserVO user) {
		String login = user.getLogin();
		if(!StringHelper.containsNonWhitespace(login)) {
			return false;
		}
		
		char[] charArr = login.toCharArray();
		for(char ch:charArr) {
			if(ch == '/') {
				return false;
			}
			if(ch < 32) {
				return false;
			}
			
		}
		if(login.indexOf('/') >= 0) {
			return false;
		}
		return login.length() >= 3;
	}
	
	/**
	 * Retrieves the roles of a user given its unique key identifier
	 * 
	 * @param identityKey The user key identifier of the user being searched
	 * @param httpRequest The HTTP request
	 * @return an xml or json representation of a the roles being search.
	 */
	@GET
	@Path("{identityKey}/roles")
	@Operation(summary = "Retrieve the roles", description = "Retrieves the roles of a user given its unique key identifier")
	@ApiResponse(responseCode = "200", description = "The user", content = {
			@Content(mediaType = "application/json", schema = @Schema(implementation = RolesVO.class)),
			@Content(mediaType = "application/xml", schema = @Schema(implementation = RolesVO.class)) })
	@ApiResponse(responseCode = "401", description = "The roles of the authenticated user are not sufficient")
	@ApiResponse(responseCode = "404", description = "The identity not found")
	@Produces({MediaType.APPLICATION_XML ,MediaType.APPLICATION_JSON})
	public Response getIdentityRoles(@PathParam("identityKey") Long identityKey, @Context HttpServletRequest request) {
		if(!isUserManagerOf(identityKey, request) && !itself(identityKey, request)) {
			return Response.serverError().status(Status.FORBIDDEN).build();
		}
		Identity identity = securityManager.loadIdentityByKey(identityKey, false);
		if(identity == null) {
			return Response.serverError().status(Status.NOT_FOUND).build();
		}

		Roles roles = securityManager.getRoles(identity);
		return Response.ok(new RolesVO(roles)).build();
	}
	
	/**
	 * Update the roles of a user given its unique key identifier
	 * 
	 * @param identityKey The user key identifier of the user being searched
	 * @param roles The updated roles
	 * @param httpRequest The HTTP request
	 * @return an xml or json representation of a the roles being search.
	 */
	@POST
	@Path("{identityKey}/roles")
	@Operation(summary = "Update the roles", description = "Update the roles of a user given its unique key identifier")
	@ApiResponse(responseCode = "200", description = "The user", content = {
			@Content(mediaType = "application/json", schema = @Schema(implementation = RolesVO.class)),
			@Content(mediaType = "application/xml", schema = @Schema(implementation = RolesVO.class)) })
	@ApiResponse(responseCode = "400", description = "The roles are missing")
	@ApiResponse(responseCode = "403", description = "The roles of the authenticated user in the default organisation are not sufficient")
	@ApiResponse(responseCode = "404", description = "The identity not found")
	@ApiResponse(responseCode = "409", description = "The identity has no roles in the default organisation", content = {
			@Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = ErrorVO.class))),
			@Content(mediaType = "application/xml", array = @ArraySchema(schema = @Schema(implementation = ErrorVO.class))) })
	@Consumes({MediaType.APPLICATION_XML ,MediaType.APPLICATION_JSON})
	@Produces({MediaType.APPLICATION_XML ,MediaType.APPLICATION_JSON})
	public Response updateRoles(@PathParam("identityKey") Long identityKey, RolesVO roles, @Context HttpServletRequest request) {
		if(identityKey == null) {
			return Response.serverError().status(Status.NOT_FOUND).build();
		}

		// The roles are updated in the default organisation, the permissions of the
		// acting user must be in the default organisation too.
		Organisation defOrganisation = organisationService.getDefaultOrganisation();
		Roles managerRoles = getRoles(request);
		if(managerRoles.isGuestOnly() || managerRoles.isInvitee()) {
			return Response.serverError().status(Status.FORBIDDEN).build();
		}
		boolean admin = managerRoles.hasRole(defOrganisation, OrganisationRoles.administrator);
		boolean rolesManager = admin || managerRoles.hasRole(defOrganisation, OrganisationRoles.rolesmanager);
		boolean userManager = rolesManager || managerRoles.hasRole(defOrganisation, OrganisationRoles.usermanager);
		if(!userManager) {
			return Response.serverError().status(Status.FORBIDDEN).build();
		}

		Identity identity = securityManager.loadIdentityByKey(identityKey, false);
		if(identity == null) {
			return Response.serverError().status(Status.NOT_FOUND).build();
		}
		if(roles == null) {
			return Response.serverError().status(Status.BAD_REQUEST).build();
		}

		RolesByOrganisation defaultRoles = securityManager.getRoles(identity).getRoles(defOrganisation);
		if(defaultRoles == null || !defaultRoles.hasSomeRoles(OrganisationRoles.values())) {
			ErrorVO error = new ErrorVO("roles.no.default.organisation", "The user has no roles in the default organisation");
			return Response.ok(new ErrorVO[] { error }).status(Status.CONFLICT).build();
		}

		// Roles the acting user is allowed to change through this endpoint
		List<OrganisationRoles> changeableRoles = new ArrayList<>(List.of(OrganisationRoles.guest,
				OrganisationRoles.invitee, OrganisationRoles.user, OrganisationRoles.author));
		if(rolesManager) {
			changeableRoles.addAll(List.of(OrganisationRoles.groupmanager, OrganisationRoles.poolmanager,
					OrganisationRoles.curriculummanager, OrganisationRoles.usermanager,
					OrganisationRoles.learnresourcemanager, OrganisationRoles.selectusmanager));
		}
		if(admin) {
			changeableRoles.addAll(List.of(OrganisationRoles.administrator, OrganisationRoles.sysadmin));
		}

		// Start with the current roles, roles not available in RolesVO stay unchanged
		List<OrganisationRoles> currentRoles = new ArrayList<>();
		for(OrganisationRoles role:OrganisationRoles.values()) {
			if(defaultRoles.hasRole(role)) {
				currentRoles.add(role);
			}
		}

		List<OrganisationRoles> newRoles;
		if(roles.isGuestOnly() || roles.isInvitee()) {
			// Guest and invitee remove all other roles, the acting user must be allowed to change all of them
			if(!changeableRoles.containsAll(currentRoles)) {
				return Response.serverError().status(Status.FORBIDDEN).build();
			}
			newRoles = List.of(roles.isGuestOnly() ? OrganisationRoles.guest : OrganisationRoles.invitee);
		} else {
			newRoles = new ArrayList<>(currentRoles);
			newRoles.remove(OrganisationRoles.guest);
			newRoles.remove(OrganisationRoles.invitee);
			setRole(newRoles, OrganisationRoles.user, true, changeableRoles);
			setRole(newRoles, OrganisationRoles.author, roles.isAuthor(), changeableRoles);
			setRole(newRoles, OrganisationRoles.groupmanager, roles.isGroupManager(), changeableRoles);
			setRole(newRoles, OrganisationRoles.poolmanager, roles.isPoolAdmin(), changeableRoles);
			setRole(newRoles, OrganisationRoles.curriculummanager, roles.isCurriculumManager(), changeableRoles);
			setRole(newRoles, OrganisationRoles.selectusmanager, roles.isSelectusManager(), changeableRoles);
			setRole(newRoles, OrganisationRoles.usermanager, roles.isUserManager(), changeableRoles);
			setRole(newRoles, OrganisationRoles.learnresourcemanager, roles.isInstitutionalResourceManager(), changeableRoles);
			setRole(newRoles, OrganisationRoles.administrator, roles.isOlatAdmin(), changeableRoles);
			setRole(newRoles, OrganisationRoles.sysadmin, roles.isSystemAdmin(), changeableRoles);
		}

		Identity actingIdentity = getIdentity(request);
		RolesByOrganisation modifiedRoles = new RolesByOrganisation(defOrganisation, newRoles);
		securityManager.updateRoles(actingIdentity, identity, modifiedRoles);
		dbInstance.commit();// make sure all is committed before loading the roles again
		Roles updatedRoles = securityManager.getRoles(identity);
		return Response.ok(new RolesVO(updatedRoles)).build();
	}

	private void setRole(List<OrganisationRoles> roles, OrganisationRoles role, boolean enabled, List<OrganisationRoles> changeableRoles) {
		if(!changeableRoles.contains(role)) return;

		if(enabled) {
			if(!roles.contains(role)) {
				roles.add(role);
			}
		} else {
			roles.remove(role);
		}
	}
	
	/**
	 * Retrieves the status of a user given its unique key identifier
	 * 
	 * @param identityKey The user key identifier of the user being searched
	 * @param httpRequest The HTTP request
	 * @return an xml or json representation of a the status being search.
	 */
	@GET
	@Path("{identityKey}/status")
	@Operation(summary = "Retrieve the status", description = """			
		Retrieves the status of a user given its unique key identifier:\n"
		 <ul>\n 
		  <li>1: Permanent user (Same as 2, but user can not be deactivated/deleted)</li>  \n 
		  <li>2: activ (Normal state)</li>  \n 
		  <li>101: login denied (Temporarily not allowed to log in)</li>  \n 
		  <li>102: pending (User not yet activated, not allowed to log in )</li>  \n 
		  <li>103: inactive (Ready for deletion. User can be re-activated)</li>  \n 
		  <li>(199): deleted (User and all user data deleted. Never set this status manually, call the delete endpoint instead)</li>  \n 
		 </ul>\n
		""")
	@ApiResponse(responseCode = "200", description = "The user", content = {
			@Content(mediaType = "application/json", schema = @Schema(implementation = StatusVO.class)),
			@Content(mediaType = "application/xml", schema = @Schema(implementation = StatusVO.class)) })
	@ApiResponse(responseCode = "401", description = "The roles of the authenticated user are not sufficient")
	@ApiResponse(responseCode = "404", description = "The identity not found")
	@Produces({MediaType.APPLICATION_XML ,MediaType.APPLICATION_JSON})
	public Response getStatus(@PathParam("identityKey") Long identityKey, @Context HttpServletRequest request) {
		boolean isUserManager = isUserManagerOf(identityKey, request);
		if(!isUserManager) {
			return Response.serverError().status(Status.FORBIDDEN).build();
		}
		Identity identity = securityManager.loadIdentityByKey(identityKey, false);
		if(identity == null) {
			return Response.serverError().status(Status.NOT_FOUND).build();
		}

		StatusVO status = new StatusVO();
		status.setStatus(identity.getStatus());
		return Response.ok(status).build();
	}
	
	/**
	 * Update the status of a user given its unique key identifier:
	 * <ul>
	 * 	<li>1: Permanent user (Same as 2, but user can not be deactivated/deleted)</li> 
	 * 	<li>2: activ (Normal state)</li> 
	 *  <li>101: login denied (Temporarily not allowed to log in)</li> 
	 *  <li>102: pending (User not yet activated, not allowed to log in )</li> 
	 *  <li>103: inactive (Ready for deletion. User can be re-activated)</li> 
	 *  <li>(199): deleted (User and all user data deleted. Never set this status manually, call the delete endpoint instead)</li> 
	 * </ul>
	 * 
	 * @param identityKey The user key identifier of the user being searched
	 * @param status The status to update
	 * @param httpRequest The HTTP request
	 * @return An xml or json representation of a the status after update.
	 */
	@POST
	@Path("{identityKey}/status")
	@Operation(summary = "Update the status of a user", description = """			
		Update the status of a user given its unique key identifier:\n"
		 <ul>\n 
		  <li>1: Permanent user (Same as 2, but user can not be deactivated/deleted)</li>  \n 
		  <li>2: activ (Normal state)</li>  \n 
		  <li>101: login denied (Temporarily not allowed to log in)</li>  \n 
		  <li>102: pending (User not yet activated, not allowed to log in )</li>  \n 
		  <li>103: inactive (Ready for deletion. User can be re-activated)</li>  \n 
		  <li>(199): deleted (User and all user data deleted. Never set this status manually, call the delete endpoint instead)</li>  \n 
		 </ul>\n
		""")
	@ApiResponse(responseCode = "200", description = "The user", content = {
			@Content(mediaType = "application/json", schema = @Schema(implementation = StatusVO.class)),
			@Content(mediaType = "application/xml", schema = @Schema(implementation = StatusVO.class)) })
	@ApiResponse(responseCode = "401", description = "The roles of the authenticated user are not sufficient")
	@ApiResponse(responseCode = "404", description = "The identity not found")
	@Consumes({MediaType.APPLICATION_XML ,MediaType.APPLICATION_JSON})
	@Produces({MediaType.APPLICATION_XML ,MediaType.APPLICATION_JSON})
	public Response updateStatus(@PathParam("identityKey") Long identityKey, StatusVO status, @Context HttpServletRequest request) {
		Identity actingIdentity = getIdentity(request);
		boolean isUserManager = isUserManagerOf(identityKey, request);
		if(actingIdentity == null || !isUserManager) {
			return Response.serverError().status(Status.FORBIDDEN).build();
		}
		Identity identity = securityManager.loadIdentityByKey(identityKey, false);
		if(identity == null) {
			return Response.serverError().status(Status.NOT_FOUND).build();
		}
		
		Integer newStatus = status.getStatus();
		identity = securityManager.saveIdentityStatus(identity, newStatus, actingIdentity);
		StatusVO reloadedStatus = new StatusVO();
		reloadedStatus.setStatus(identity.getStatus());
		return Response.ok(reloadedStatus).build();
	}
	
	/**
	 * Retrieves the preferences of a user given its unique key identifier
	 * 
	 * @param identityKey The user key identifier of the user being searched
	 * @param httpRequest The HTTP request
	 * @return an xml or json representation of a the roles being search.
	 */
	@GET
	@Path("{identityKey}/preferences")
	@Operation(summary = "Retrieve the preferences", description = "Retrieves the preferences of a user given its unique key identifier")
	@ApiResponse(responseCode = "200", description = "The preferences", content = {
			@Content(mediaType = "application/json", schema = @Schema(implementation = PreferencesVO.class)),
			@Content(mediaType = "application/xml", schema = @Schema(implementation = PreferencesVO.class)) })
	@ApiResponse(responseCode = "401", description = "The roles of the authenticated user are not sufficient")
	@ApiResponse(responseCode = "404", description = "The identity not found")
	@Produces({MediaType.APPLICATION_XML ,MediaType.APPLICATION_JSON})
	public Response getUserPreferences(@PathParam("identityKey") Long identityKey, @Context HttpServletRequest request) {
		boolean isUserManager = isUserManagerOf(identityKey, request);
		if(!isUserManager) {
			return Response.serverError().status(Status.FORBIDDEN).build();
		}
		
		Identity identity = securityManager.loadIdentityByKey(identityKey, false);
		if(identity == null) {
			return Response.serverError().status(Status.NOT_FOUND).build();
		}
		
		Preferences prefs = identity.getUser().getPreferences();
		return Response.ok(new PreferencesVO(prefs)).build();
	}
	
	/**
	 * Update the preferences of a user given its unique key identifier
	 * 
	 * @param identityKey The user key identifier of the user being searched
	 * @param preferences The updated preferences
	 * @param httpRequest The HTTP request
	 * @return an xml or json representation of a the roles being search.
	 */
	@POST
	@Path("{identityKey}/preferences")
	@Operation(summary = "Update the preferences", description = "Update the preferences of a user given its unique key identifier")
	@ApiResponse(responseCode = "200", description = "The user", content = {
			@Content(mediaType = "application/json", schema = @Schema(implementation = PreferencesVO.class)),
			@Content(mediaType = "application/xml", schema = @Schema(implementation = PreferencesVO.class)) })
	@ApiResponse(responseCode = "401", description = "The roles of the authenticated user are not sufficient")
	@ApiResponse(responseCode = "404", description = "The identity not found")
	@Consumes({MediaType.APPLICATION_XML ,MediaType.APPLICATION_JSON})
	@Produces({MediaType.APPLICATION_XML ,MediaType.APPLICATION_JSON})
	public Response updatePreferences(@PathParam("identityKey") Long identityKey, PreferencesVO preferences, @Context HttpServletRequest request) {
		boolean isUserManager = isUserManagerOf(identityKey, request);
		if(!isUserManager) {
			return Response.serverError().status(Status.FORBIDDEN).build();
		}
		Identity identity = securityManager.loadIdentityByKey(identityKey, false);
		if(identity == null) {
			return Response.serverError().status(Status.NOT_FOUND).build();
		}

		Preferences prefs = identity.getUser().getPreferences();
		prefs.setLanguage(preferences.getLanguage());
		userManager.updateUserFromIdentity(identity);
		return Response.ok(new PreferencesVO(prefs)).build();
	}

	@Path("{identityKey}/relations")
	public IdentityToIdentityRelationsWebService getRelations(@PathParam("identityKey") Long identityKey, @Context HttpServletRequest request) {
		if(!isUserManagerOf(identityKey, request)) {
			throw new WebApplicationException(Status.FORBIDDEN);
		}
		Identity identity = securityManager.loadIdentityByKey(identityKey, false);
		if(identity == null) {
			throw new WebApplicationException(Status.NOT_FOUND);
		}
		return new IdentityToIdentityRelationsWebService(identity);
	}

	/**
	 * Retrieves an user given its unique key identifier
	 * 
	 * @param identityKey The user key identifier of the user being searched
	 * @param withPortrait If true return the portrait as Base64 (default false)
	 * @param httpRequest The HTTP request
	 * @return an xml or json representation of a the user being search. The xml
	 *         correspond to a <code>UserVO</code>. <code>UserVO</code> is a
	 *         simplified representation of the <code>User</code> and <code>Identity</code>
	 */
	@GET
	@Path("{identityKey}")
	@Operation(summary = "Retrieve a user", description = "Retrieves an user given its unique key identifier")
	@ApiResponse(responseCode = "200", description = "The user", content = {
			@Content(mediaType = "application/json", schema = @Schema(implementation = UserVO.class)),
			@Content(mediaType = "application/xml", schema = @Schema(implementation = UserVO.class)) })
	@ApiResponse(responseCode = "403", description = "The roles of the authenticated user are not sufficient")
	@ApiResponse(responseCode = "404", description = "The identity not found")
	@Produces({MediaType.APPLICATION_XML ,MediaType.APPLICATION_JSON})
	public Response findById(@PathParam("identityKey") Long identityKey, @QueryParam("withPortrait") @DefaultValue("false") Boolean withPortrait,
			@Context HttpServletRequest httpRequest) {
		Identity actingIdentity = getIdentity(httpRequest);
		Identity identity = securityManager.loadIdentityByKey(identityKey, false);
		if(identity == null) {
			return Response.serverError().status(Status.NOT_FOUND).build();
		}
		if(actingIdentity == null
				|| (!actingIdentity.getKey().equals(identityKey) && !isUserManagerOf(identityKey, httpRequest))) {
			return Response.serverError().status(Status.FORBIDDEN).build();
		}
		
		// User managers can see all informations, and I can see all my informations
		UserVO userVO = get(identity, null, true, true, withPortrait);
		return Response.ok(userVO).build();
	}
	
	@GET
	@Path("{identityKey}/lifecycle")
	@Operation(summary = "Get lifecycle information of user", description = "Get lifecycle information of user")
	@ApiResponse(responseCode = "200", description = "The user", content = {
			@Content(mediaType = "application/json", schema = @Schema(implementation = UserLifecycleVO.class)),
			@Content(mediaType = "application/xml", schema = @Schema(implementation = UserLifecycleVO.class)) })
	@ApiResponse(responseCode = "403", description = "The roles of the authenticated user are not sufficient")
	@ApiResponse(responseCode = "404", description = "The identity not found")
	@Produces({MediaType.APPLICATION_XML ,MediaType.APPLICATION_JSON})
	public Response getUserLifecycle(@PathParam("identityKey") Long identityKey,
			@Context HttpServletRequest httpRequest) {
		Identity identity = securityManager.loadIdentityByKey(identityKey, false);
		if(identity == null) {
			return Response.serverError().status(Status.NOT_FOUND).build();
		}
		if(!isUserManagerOf(identityKey, httpRequest)) {
			return Response.serverError().status(Status.FORBIDDEN).build();
		}
		UserLifecycleVO lifecycleVO = UserLifecycleVO.valueOf(identity);
		return Response.ok(lifecycleVO).build();
	}
	
	/**
	 * Update a user. If the expiration date is set, the expiration will be update.
	 * If there aren't any dates (expiration and inactivation), the user is reactivated.
	 * 
	 * @param identityKey The user key identifier
	 * @param lifecycle The user life-cycle data
	 * @param request The HTTP request
	 * @return <code>User</code> object. The operation status (success or fail)
	 */
	@POST
	@Path("{identityKey}/lifecycle")
	@Operation(summary = "Update a user's expiration date", description = "Update a user. If the expiration date is set, the expiration will be update. If there aren't any dates (expiration and inactivation), the user is reactivated.")
	@ApiResponse(responseCode = "200", description = "The user", content = {
			@Content(mediaType = "application/json", schema = @Schema(implementation = UserLifecycleVO.class)),
			@Content(mediaType = "application/xml", schema = @Schema(implementation = UserLifecycleVO.class)) })
	@ApiResponse(responseCode = "403", description = "The roles of the authenticated user are not sufficient")
	@ApiResponse(responseCode = "404", description = "The identity not found")
	@Consumes({MediaType.APPLICATION_XML, MediaType.APPLICATION_JSON})
	@Produces({MediaType.APPLICATION_XML, MediaType.APPLICATION_JSON})
	public Response postLifecycle(@PathParam("identityKey") Long identityKey, UserLifecycleVO lifecycle, @Context HttpServletRequest request) {
		return update(identityKey, lifecycle, request);
	}
	
	/**
	 * Update a user. If the expiration date is set, the expiration will be update.
	 * If there aren't any dates (expiration and inactivation), the user is reactivated.
	 * 
	 * @param identityKey The user key identifier
	 * @param lifecycle The user life-cycle data
	 * @param request The HTTP request
	 * @return <code>User</code> object. The operation status (success or fail)
	 */
	@PUT
	@Path("{identityKey}/lifecycle")
	@Operation(summary = "Update a user's expiration date", description = "Update a user. If the expiration date is set, the expiration will be update. If there aren't any dates (expiration and inactivation), the user is reactivated.")
	@ApiResponse(responseCode = "200", description = "The user", content = {
			@Content(mediaType = "application/json", schema = @Schema(implementation = UserLifecycleVO.class)),
			@Content(mediaType = "application/xml", schema = @Schema(implementation = UserLifecycleVO.class)) })
	@ApiResponse(responseCode = "403", description = "The roles of the authenticated user are not sufficient")
	@ApiResponse(responseCode = "404", description = "The identity not found")
	@Consumes({MediaType.APPLICATION_XML, MediaType.APPLICATION_JSON})
	@Produces({MediaType.APPLICATION_XML, MediaType.APPLICATION_JSON})
	public Response putLifecycle(@PathParam("identityKey") Long identityKey, UserLifecycleVO lifecycle, @Context HttpServletRequest request) {
		return update(identityKey, lifecycle, request);
	}
	
	private Response update(Long identityKey, UserLifecycleVO lifecycle, HttpServletRequest request) {
		if(lifecycle == null) {
			return Response.serverError().status(Status.NO_CONTENT).build();
		}
		if(!isUserManagerOf(identityKey, request)) {
			return Response.serverError().status(Status.FORBIDDEN).build();
		}

		Identity retrievedIdentity = securityManager.loadIdentityByKey(identityKey, false);
		if(retrievedIdentity == null) {
			return Response.serverError().status(Status.NOT_FOUND).build();
		}
		
		Identity updatedIdentity;
		if(lifecycle.getExpirationDate() == null && lifecycle.getInactivationDate() == null) {
			updatedIdentity = securityManager.reactivatedIdentity(retrievedIdentity, true);
		} else if(lifecycle.getExpirationDate() != null) {
			updatedIdentity = securityManager.saveIdentityExpirationDate(retrievedIdentity, lifecycle.getExpirationDate(), getIdentity(request));
		} else {
			return Response.ok().status(Status.NOT_MODIFIED).build();
		}
		UserLifecycleVO lifecycleVo = UserLifecycleVO.valueOf(updatedIdentity);
		return Response.ok(lifecycleVo).build();
	}
	
	
	@Path("{identityKey}/folders")
	@Operation(summary = "Retrieve folders", description = "Retrieves folders from a user given its unique key identifier")
	@ApiResponse(responseCode = "200", description = "The folders")
	@ApiResponse(responseCode = "401", description = "The roles of the authenticated user are not sufficient")
	@ApiResponse(responseCode = "404", description = "The identity not found")
	public UserFoldersWebService getFoldersWebService(@PathParam("identityKey") Long identityKey) {
		Identity identity = securityManager.loadIdentityByKey(identityKey, false);
		if(identity == null) {
			throw new WebApplicationException(Response.serverError().status(Status.NOT_FOUND).build());
		}
		// User can access other personal folders, evaluation of access permissions are delegated
		// to UserFoldersWebService.
		return new UserFoldersWebService(identity);
	}
	
	@Path("{identityKey}/courses")
	@Operation(summary = "Retrieve courses", description = "Retrieves courses from a user given its unique key identifier")
	@ApiResponse(responseCode = "200", description = "The courses")
	@ApiResponse(responseCode = "403", description = "The roles of the authenticated user are not sufficient")
	@ApiResponse(responseCode = "404", description = "The identity not found")
	public UserCoursesWebService getCoursesWebService(@PathParam("identityKey") Long identityKey,
			@Context HttpServletRequest request) {
		Identity identity = securityManager.loadIdentityByKey(identityKey, false);
		if(identity == null) {
			throw new WebApplicationException(Response.serverError().status(Status.NOT_FOUND).build());
		}
		if(!isUserManagerOf(identityKey, request) && !itself(identityKey, request)) {
			throw new WebApplicationException(Response.serverError().status(Status.FORBIDDEN).build());
		}
		UserCoursesWebService ws = new UserCoursesWebService(identity);
		CoreSpringFactory.autowireObject(ws);
		return ws;
	}
	
	/**
	 * Retrieves the portrait of an user
	 *
	 * @param identityKey The identity key of the user being searched
	 * @return The image
	 */
	@HEAD
	@Path("{identityKey}/portrait")
	@Operation(summary = "Retrieves the portrait of an user", description = "Retrieves the portrait of an user")
	@ApiResponse(responseCode = "200", description = "The identity has a portrait image")
	@ApiResponse(responseCode = "404", description = "The identity or the portrait not found")
	@Produces({"image/jpeg","image/jpg",MediaType.APPLICATION_OCTET_STREAM})
	public Response getPortraitHead(@PathParam("identityKey") Long identityKey) {
		Identity identity = securityManager.loadIdentityByKey(identityKey);
		if(identity == null) {
			return Response.serverError().status(Status.NOT_FOUND).build();
		}
		
		VFSLeaf portrait = userPortraitService.getPortraitImage(identity, null);
		if(portrait == null || !portrait.exists()) {
			return Response.serverError().status(Status.NOT_FOUND).build();
		}

		Date lastModified = new Date(portrait.getLastModified());
		return Response.ok().lastModified(lastModified).build();
	}
	
	/**
	 * Retrieves the portrait of an user
	 * 
	 * @param identityKey The identity key of the user being searched
	 * @return The image
	 */
	@HEAD
	@Path("{identityKey}/portrait/{size}")
	@Operation(summary = "Retrieves the portrait of an user", description = "Retrieves the portrait of an user")
	@ApiResponse(responseCode = "200", description = "The portrait as image")
	@ApiResponse(responseCode = "404", description = "The identity or the portrait not found")
	@Produces({"image/jpeg","image/jpg",MediaType.APPLICATION_OCTET_STREAM})
	public Response getOriginalPortraitHead(@PathParam("identityKey") Long identityKey, @PathParam("size") String size) {
		Identity identity = securityManager.loadIdentityByKey(identityKey);
		if(identity == null) {
			return Response.serverError().status(Status.NOT_FOUND).build();
		}

		VFSLeaf portrait = null;
		if("master".equals(size)) {
			portrait = userPortraitService.getPortraitImage(identity, null);
		} else if("big".equals(size)) {
			portrait = userPortraitService.getPortraitImage(identity, PortraitSize.medium);
		} else if("small".equals(size)) {
			portrait = userPortraitService.getPortraitImage(identity, PortraitSize.xsmall);
		}

		if(portrait == null || !portrait.exists()) {
			return Response.serverError().status(Status.NOT_FOUND).build();
		}
		Date lastModified = new Date(portrait.getLastModified());
		return Response.ok().lastModified(lastModified).build();
	}
	
	/**
	 * Retrieves the portrait of an user
	 * 
	 * @param identityKey The identity key of the user being searched
	 * @param request The REST request
	 * @return The image
	 */
	@GET
	@Path("{identityKey}/portrait")
	@Operation(summary = "Retrieves the portrait of an user", description = "Retrieves the portrait of an user")
	@ApiResponse(responseCode = "200", description = "The portrait as image")
	@ApiResponse(responseCode = "404", description = "The identity or the portrait not found")
	@Produces({"image/jpeg","image/jpg",MediaType.APPLICATION_OCTET_STREAM})
	public Response getPortrait(@PathParam("identityKey") Long identityKey, @Context Request request) {
		Identity identity = securityManager.loadIdentityByKey(identityKey);
		if(identity == null) {
			return Response.serverError().status(Status.NOT_FOUND).build();
		}
		
		VFSLeaf portrait = userPortraitService.getPortraitImage(identity, PortraitSize.medium);
		if (portrait instanceof LocalFileImpl portraitFile && portrait.exists()) {Date lastModified = new Date(portrait.getLastModified());
			Response.ResponseBuilder response = request.evaluatePreconditions(lastModified);
			if(response == null) {
				response = Response.ok(portraitFile.getBasefile()).lastModified(lastModified).cacheControl(cc);
			}
			return response.build();
		}
		
		return Response.serverError().status(Status.NOT_FOUND).build();
	}
	
	/**
	 * Upload the portrait of an user
	 * 
	 * @param identityKey The user key identifier of the user being searched
	 * @param file The image
	 * @param request The REST request
	 * @return The image
	 */
	@POST
	@Path("{identityKey}/portrait")
	@Operation(summary = "Upload the portrait of an user", description = "Upload the portrait of an user")
	@ApiResponse(responseCode = "200", description = "The portrait as image")
	@ApiResponse(responseCode = "403", description = "Not authorized")
	@ApiResponse(responseCode = "404", description = "The identity or the portrait not found")
	@Consumes({MediaType.MULTIPART_FORM_DATA})
	public Response postPortrait(@PathParam("identityKey") Long identityKey, @Context HttpServletRequest request) {
		MultipartReader partsReader = null;
		try {
			Identity identity = securityManager.loadIdentityByKey(identityKey);
			if(identity == null) {
				return Response.serverError().status(Status.NOT_FOUND).build();
			}
			
			Identity authIdentity = getUserRequest(request).getIdentity();
			if(!isUserManagerOf(identityKey, request) && !identity.getKey().equals(authIdentity.getKey())) {
				return Response.serverError().status(Status.FORBIDDEN).build();
			}
			partsReader = new MultipartReader(request);
			File tmpFile = partsReader.getFile();
			String filename = partsReader.getFilename();
			userPortraitService.storePortraitImage(authIdentity, identity, tmpFile, filename);
			return Response.ok().build();
		} catch (Exception e) {
			throw new WebApplicationException(e);
		} finally {
			MultipartReader.closeQuietly(partsReader);
		}
	}
	
	/**
	 * Deletes the portrait of an user
	 * 
	 * @param identityKey The identity key identifier of the user being searched
	 * @param request The REST request
	 * @return The image
	 */
	@DELETE
	@Path("{identityKey}/portrait")
	@Operation(summary = "Deletes the portrait of an user", description = "Deletes the portrait of an user")
	@ApiResponse(responseCode = "200", description = "The portrait deleted")
	@ApiResponse(responseCode = "403", description = "Not authorized")
	public Response deletePortrait(@PathParam("identityKey") Long identityKey, @Context HttpServletRequest request) {
		Identity authIdentity = getUserRequest(request).getIdentity();
		Identity identity = securityManager.loadIdentityByKey(identityKey, false);
		if(identity == null) {
			return Response.serverError().status(Status.NOT_FOUND).build();
		} else if(!isUserManagerOf(identityKey, request) && !identity.equalsByPersistableKey(authIdentity)) {
			return Response.serverError().status(Status.FORBIDDEN).build();
		}
	
		userPortraitService.deletePortraitImage(identity);
		return Response.ok().build();
	}

	@Path("{identityKey}/groups")
	public MyGroupWebService getUserGroupList(@PathParam("identityKey") Long identityKey, @Context HttpServletRequest request) {
		Identity retrievedUser = securityManager.loadIdentityByKey(identityKey, false);
		if(retrievedUser == null) {
			throw new WebApplicationException(Response.serverError().status(Status.NOT_FOUND).build());
		}
		if(!isUserManagerOf(identityKey, request) && !itself(identityKey, request)) {
			throw new WebApplicationException(Response.serverError().status(Status.FORBIDDEN).build());
		}
		MyGroupWebService ws = new MyGroupWebService(retrievedUser);
		CoreSpringFactory.autowireObject(ws);
		return ws;
	}

	/**
	 * Update an user
	 * 
	 * @param identityKey The user key identifier
	 * @param user The user datas
	 * @param request The HTTP request
	 * @return <code>User</code> object. The operation status (success or fail)
	 */
	@POST
	@Path("{identityKey}")
	@Operation(summary = "Update an user", description = "Update an user")
	@ApiResponse(responseCode = "200", description = "The user", content = {
			@Content(mediaType = "application/json", schema = @Schema(implementation = UserVO.class)),
			@Content(mediaType = "application/xml", schema = @Schema(implementation = UserVO.class)) })
	@ApiResponse(responseCode = "403", description = "The roles of the authenticated user are not sufficient")
	@ApiResponse(responseCode = "404", description = "The identity not found")
	@ApiResponse(responseCode = "406", description = "The list of validation errors", content = {
			@Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = ErrorVO.class))),
			@Content(mediaType = "application/xml", array = @ArraySchema(schema = @Schema(implementation = ErrorVO.class))) })
	@Consumes({MediaType.APPLICATION_XML, MediaType.APPLICATION_JSON})
	@Produces({MediaType.APPLICATION_XML, MediaType.APPLICATION_JSON})
	public Response update(@PathParam("identityKey") Long identityKey, UserVO user, @Context HttpServletRequest request) {
		if(user == null) {
			return Response.serverError().status(Status.NO_CONTENT).build();
		}
		
		if(!isUserManagerOf(identityKey, request)) {
			return Response.serverError().status(Status.FORBIDDEN).build();
		}

		Identity retrievedIdentity = securityManager.loadIdentityByKey(identityKey, false);
		if(retrievedIdentity == null) {
			return Response.serverError().status(Status.NOT_FOUND).build();
		}
		
		User retrievedUser = retrievedIdentity.getUser();
		Roles actingRoles = getRoles(request);
		Roles editedRoles = securityManager.getRoles(retrievedIdentity, true);
		if(!securityModule.isUserAllowedCriticalUserChanges(actingRoles, editedRoles)) {
			return Response.serverError().status(Status.FORBIDDEN).build();
		}
		
		List<ErrorVO> errors = validateUser(retrievedUser, user, request);
		if(errors.isEmpty()) {
			
			if(StringHelper.containsNonWhitespace(user.getExternalId())
					&& !user.getExternalId().equals(retrievedIdentity.getExternalId())) {
				retrievedIdentity = securityManager.setExternalId(retrievedIdentity, user.getExternalId());
				retrievedUser = retrievedIdentity.getUser();
			}
			String oldEmail = retrievedUser.getEmail();
			post(retrievedUser, user, getLocale(request));
			userManager.updateUser(retrievedIdentity, retrievedUser);
			securityManager.deleteInvalidAuthenticationsByEmail(oldEmail);
			return Response.ok(get(retrievedIdentity, true, true)).build();
		}
		
		//content not ok
		ErrorVO[] errorVos = new ErrorVO[errors.size()];
		errors.toArray(errorVos);
		return Response.ok(errorVos).status(Status.NOT_ACCEPTABLE).build();
	}

	private List<ErrorVO> validateUser(User user, UserVO userVo, HttpServletRequest request) {
		Locale locale = getLocale(request);
		List<ErrorVO> errors = new ArrayList<>();
		List<UserPropertyHandler> propertyHandlers = userManager.getUserPropertyHandlersFor(PROPERTY_HANDLER_IDENTIFIER, false);
		validateProperty(user, UserConstants.FIRSTNAME, userVo.getFirstName(), propertyHandlers, errors, userManager, locale);
		validateProperty(user, UserConstants.LASTNAME, userVo.getLastName(), propertyHandlers, errors, userManager, locale);
		validateProperty(user, UserConstants.EMAIL, userVo.getEmail(), propertyHandlers, errors, userManager, locale);
		for (UserPropertyHandler propertyHandler : propertyHandlers) {
			if(!UserConstants.FIRSTNAME.equals(propertyHandler.getName())
					&& !UserConstants.LASTNAME.equals(propertyHandler.getName())
					&& !UserConstants.EMAIL.equals(propertyHandler.getName())) {
				validateProperty(user, userVo, propertyHandler, errors, userManager, locale);
			}
		}
		return errors;
	}
	
	private boolean validateProperty(User user, String name, String value, List<UserPropertyHandler> handlers, List<ErrorVO> errors, UserManager um, Locale locale) {
		for(UserPropertyHandler handler:handlers) {
			if(handler.getName().equals(name)) {
				return validateProperty(user, value, handler, errors, um, locale);
			}
		}
		return true;
	}
	
	private boolean validateProperty(User user, UserVO userVo, UserPropertyHandler userPropertyHandler, List<ErrorVO> errors, UserManager um, Locale locale) {
		String value = userVo.getProperty(userPropertyHandler.getName());
		return validateProperty(user, value, userPropertyHandler, errors, um, locale);
	}
	
	private boolean validateProperty(User user, String value, UserPropertyHandler userPropertyHandler, List<ErrorVO> errors, UserManager um, Locale locale) {
		ValidationError error = new ValidationError();
		if(!StringHelper.containsNonWhitespace(value) && um.isMandatoryUserProperty(PROPERTY_HANDLER_IDENTIFIER, userPropertyHandler)) {
			Translator translator = new PackageTranslator("org.olat.core", locale);
			String translation = translator.translate("new.form.mandatory");
			errors.add(new ErrorVO("org.olat.core:new.form.mandatory:" + userPropertyHandler.getName(), translation));
			return false;
		}
		
		value = parseUserProperty(value, userPropertyHandler, locale);
		
		if (!userPropertyHandler.isValidValue(user, value, error, locale)) {
			String pack = userPropertyHandler.getClass().getPackage().getName();
			Translator translator = new PackageTranslator(pack, locale);
			String translation = translator.translate(error.getErrorKey(), error.getArgs());
			errors.add(new ErrorVO(pack, error.getErrorKey(), translation));
			return false;
		} else if((userPropertyHandler.getName().equals(UserConstants.INSTITUTIONALEMAIL) && StringHelper.containsNonWhitespace(value)) 
				|| userPropertyHandler.getName().equals(UserConstants.EMAIL)) {
			if (!userManager.isEmailAllowed(value, user)) {
				String pack = userPropertyHandler.getClass().getPackage().getName();
				Translator translator = new PackageTranslator(pack, locale);
				String translation = translator.translate("form.name." + userPropertyHandler.getName() + ".error.exists", new String[] { value });
				translation += " (" + value + ")";
				errors.add(new ErrorVO("org.olat.user.propertyhandlers:new.form.name." + userPropertyHandler.getName() + ".exists", translation));
			}
		}
		
		return true;
	}

	/**
	 * Delete an user from the system
	 * 
	 * @param identityKey The user key identifier
	 * @param request The HTTP request
	 * @return <code>Response</code> object. The operation status (success or fail)
	 */
	@DELETE
	@Path("{identityKey}")
	@Operation(summary = "Delete an user from the system", description = "Delete an user from the system")
	@ApiResponse(responseCode = "200", description = "The user is removed from the group")
	@ApiResponse(responseCode = "403", description = "he roles of the authenticated user are not sufficient")
	@ApiResponse(responseCode = "404", description = "The identity not found")
	@ApiResponse(responseCode = "500", description = "Unknown problem while deleting, see olat.log")
	public Response delete(@PathParam("identityKey") Long identityKey, @Context HttpServletRequest request) {
		Identity actingIdentity = getIdentity(request);
		if(actingIdentity == null || !isUserManagerOf(identityKey, request)) {
			return Response.serverError().status(Status.FORBIDDEN).build();
		}
		
		Identity identity = securityManager.loadIdentityByKey(identityKey, false);
		if(identity == null) {
			return Response.serverError().status(Status.NOT_FOUND).build();
		}
		boolean success = userLifecycleManager.deleteIdentity(identity, actingIdentity);
		if (success) {
			return Response.ok().build();			
		} else {
			return Response.serverError().status(Status.INTERNAL_SERVER_ERROR).build();
		}
	}
	
	private boolean isUserManager(HttpServletRequest request) {
		Roles managerRoles = getRoles(request);
		return managerRoles.isUserManager() || managerRoles.isRolesManager() || managerRoles.isAdministrator();
	}
	
	private boolean isUserManagerOf(Long identityKey, HttpServletRequest request) {
		if(identityKey == null) return false;
		
		Roles managerRoles = getRoles(request);
		if(managerRoles.isInvitee() || managerRoles.isGuestOnly()) {
			return false;
		}
		if(!managerRoles.isUserManager() && !managerRoles.isRolesManager() && !managerRoles.isAdministrator()) {
			return false;
		}
		Roles identityRoles = securityManager.getRoles(new IdentityRefImpl(identityKey));
		return managerRoles.isManagerOf(OrganisationRoles.administrator, identityRoles)
				|| managerRoles.isManagerOf(OrganisationRoles.usermanager, identityRoles)
				|| managerRoles.isManagerOf(OrganisationRoles.rolesmanager, identityRoles);
		
	}
	
	/**
	 * Search a user by user name. This is an exact match and search a unique user
	 * in the old identity name, the new nick name and the authentications user names.
	 * 
	 * @param username The user name to search for
	 * @param request The HTTP request
	 * @return A unique userVo, with all properties, inclusive administrative properties
	 */
	@GET
	@Path("username")
	@Operation(summary = "Search a user by user name", description = "Search a user by user name. This is an exact match and search a unique user in the old identity name, the new nick name and the authentications user names.")
	@ApiResponse(responseCode = "200", description = "A unique user has been successfully found")
	@ApiResponse(responseCode = "403", description = "he roles of the authenticated user are not sufficient")
	@ApiResponse(responseCode = "404", description = "The identity not found")
	@ApiResponse(responseCode = "500", description = "Unknown problem, see olat.log")
	public Response searchByUsername(@QueryParam("username") String username, @Context HttpServletRequest request) {
		Identity actingIdentity = getIdentity(request);
		if(actingIdentity == null || !isUserManager(request)) {
			return Response.serverError().status(Status.FORBIDDEN).build();
		}
		
		Identity identity = securityManager.findIdentityByUsername(username);
		if(identity == null) {
			return Response.serverError().status(Status.NOT_FOUND).build();
		}
		if(!isUserManagerOf(identity.getKey(), request)) {
			return Response.serverError().status(Status.FORBIDDEN).build();
		}
		return Response.ok(get(identity, true, true)).build();
	}
	
	@POST
	@Path("{identityKey}/username")
	@Operation(summary = "Rename an user", description = "Rename an user")
	@ApiResponse(responseCode = "200", description = "The user has been successfully renamed")
	@ApiResponse(responseCode = "403", description = "The roles of the authenticated user are not sufficient")
	@ApiResponse(responseCode = "404", description = "The identity not found")
	@ApiResponse(responseCode = "500", description = "Unknown problem, see olat.log")
	public Response renamePost(@PathParam("identityKey") Long identityKey, @QueryParam("username") String username, @Context HttpServletRequest request) {
		return renamePut(identityKey, username, request);
	}
	
	@PUT
	@Path("{identityKey}/username")
	@Operation(summary = "Rename an user", description = "Rename an user")
	@ApiResponse(responseCode = "200", description = "The user has been successfully renamed")
	@ApiResponse(responseCode = "403", description = "The roles of the authenticated user are not sufficient")
	@ApiResponse(responseCode = "404", description = "The identity not found")
	@ApiResponse(responseCode = "500", description = "Unknown problem, see olat.log")
	public Response renamePut(@PathParam("identityKey") Long identityKey, @QueryParam("username") String username, @Context HttpServletRequest request) {
		Identity actingIdentity = getIdentity(request);
		if(actingIdentity == null || !isUserManagerOf(identityKey, request)) {
			return Response.serverError().status(Status.FORBIDDEN).build();
		}
		
		Identity identity = securityManager.loadIdentityByKey(identityKey, false);
		if(identity == null) {
			return Response.serverError().status(Status.NOT_FOUND).build();
		}
		
		Map<String, AuthenticationProviderSPI> providers = CoreSpringFactory.getBeansOfType(AuthenticationProviderSPI.class);
		List<Authentication> authentications = securityManager.getAuthentications(identity);
		List<ErrorVO> errors = new ArrayList<>();
		List<Authentication> manageableAuthentications = new ArrayList<>();
		for(Authentication authentication:authentications) {
			AuthenticationProviderSPI provider = getProvider(authentication, providers);
			if(provider != null && provider.canChangeAuthenticationUsername(authentication.getProvider())) {
				if(provider.changeAuthenticationUsername(authentication, username)) {
					manageableAuthentications.add(authentication);
				} else {
					log.info("Cannot change authentication user name for identity:{} and provider: {}", identityKey, authentication.getProvider());
					errors.add(new ErrorVO());
				}
				
			}
		}
		
		if(!errors.isEmpty()) {
			return Response.ok(errors).status(Status.CONFLICT).build();
		}
		
		identity.getUser().setProperty(UserConstants.NICKNAME, username);
		if(userManager.updateUserFromIdentity(identity)) {
			for(Authentication authentication:manageableAuthentications) {
				AuthenticationProviderSPI provider = getProvider(authentication, providers);
				if(provider != null) {
					provider.changeAuthenticationUsername(authentication, username);
				}
			}
		} else {
			return Response.serverError()
					.status(Status.CONFLICT).build();
		}
		dbInstance.commit();
		return Response.ok().build();
	}
	
	private AuthenticationProviderSPI getProvider(Authentication authentication, Map<String, AuthenticationProviderSPI> providers) {
		for(AuthenticationProviderSPI provider:providers.values()) {
			List<String> names = provider.getProviderNames();
			if(names.contains(authentication.getProvider())) {
				return provider;
			}	
		}
		return null;
	}
}